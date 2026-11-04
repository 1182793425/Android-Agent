package com.agentlab.bex.layer04_agent.connections

import com.agentlab.bex.layer04_agent.protocol.*
import com.agentlab.bex.layer05_common.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.io.IOException
import java.util.Locale

/** 多配置共用的 Chat Completions 协议；Provider 名称与实际协议解耦。 */
class CompatibleAiConnection : AiConnection {
    override val providerId = "openai-compatible"
    override val displayName = "OpenAI-compatible"
    override val supportsToolCalls = true
    companion object {
        fun valid(profile: ModelProfile, requireModel: Boolean = true): Boolean = runCatching {
            val uri = URI(profile.baseUrl)
            uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null && uri.query == null && uri.fragment == null &&
                profile.apiKey.isNotBlank() && profile.apiKey.none { it.isISOControl() } &&
                (!requireModel || profile.model.isNotBlank()) && profile.providerId.isNotBlank()
        }.getOrDefault(false)
    }
    private suspend fun httpRequest(profile: ModelProfile, path: String, body: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
        if (!valid(profile, requireModel = body != null)) throw AiException(ChatFailure.CONFIGURATION)
        val connection = URL(profile.baseUrl.trimEnd('/') + path).openConnection() as HttpURLConnection
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 20_000
            connection.readTimeout = 90_000
            connection.requestMethod = if (body == null) "GET" else "POST"
            connection.setRequestProperty("Authorization", "Bearer ${profile.apiKey}")
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            if (body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                // 不输出厂商正文，正文可能含请求数据；能力结论仅依据明确的参数不支持错误。
                val error = connection.errorStream?.bufferedReader()?.use { it.readText().take(8192) }.orEmpty().lowercase(Locale.ROOT)
                val featureRejected = Regex("(reasoning|thinking)( mode)? (is |are )?not supported|does not support (reasoning|thinking)").containsMatchIn(error) ||
                    error.contains("unsupported parameter") && (error.contains("reasoning") || error.contains("thinking"))
                if (status in listOf(400, 422) && featureRejected) throw ReasoningRejected()
                throw AiException(when (status) {
                    401, 403 -> ChatFailure.AUTHENTICATION
                    402, 429 -> ChatFailure.RATE_LIMIT
                    413 -> ChatFailure.CONTEXT_LIMIT
                    400, 404, 405, 422 -> ChatFailure.REQUEST_REJECTED
                    else -> ChatFailure.NETWORK
                })
            }
            connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                if (body?.optBoolean("stream") != true) JSONObject(reader.readText()) else {
                    val content = StringBuilder()
                    val reasoning = StringBuilder()
                    var usage: JSONObject? = null
                    var finish = ""
                    reader.lineSequence().forEach { line ->
                        if (line.startsWith("data:")) {
                            val data = line.removePrefix("data:").trim()
                            if (data.isNotEmpty() && data != "[DONE]") {
                                val chunk = JSONObject(data)
                                if (chunk.has("error")) throw AiException(ChatFailure.REQUEST_REJECTED)
                                chunk.optJSONObject("usage")?.let { usage = it }
                                chunk.optJSONArray("choices")?.optJSONObject(0)?.let { choice ->
                                    val delta = choice.optJSONObject("delta")
                                    delta?.optString("content")?.takeUnless { it == "null" }?.let(content::append)
                                    delta?.optString("reasoning_content")?.takeUnless { it == "null" }?.let(reasoning::append)
                                    choice.optString("finish_reason").takeIf { it.isNotEmpty() && it != "null" }?.let { finish = it }
                                }
                            }
                        }
                    }
                    if (finish.isEmpty() && content.isEmpty() && reasoning.isEmpty()) throw AiException(ChatFailure.RESPONSE)
                    JSONObject().put("choices", JSONArray().put(JSONObject().put("finish_reason", finish)
                        .put("message", JSONObject().put("content", content.toString()).put("reasoning_content", reasoning.toString()))))
                        .apply { usage?.let { put("usage", it) } }
                }
            }
        } catch (e: IOException) { throw AiException(ChatFailure.NETWORK)
        } catch (e: org.json.JSONException) { throw AiException(ChatFailure.RESPONSE)
        } finally { connection.disconnect() }
    }
    private fun thinking(body: JSONObject, profile: ModelProfile, effort: ThinkingEffort) {
        val enabled = effort != ThinkingEffort.OFF
        val level = effort.name.lowercase(Locale.ROOT)
        when (profile.dialect) {
            ReasoningDialect.NONE -> if (enabled) throw AiException(ChatFailure.CONFIGURATION)
            ReasoningDialect.DEEPSEEK -> {
                body.put("thinking", JSONObject().put("type", if (enabled) "enabled" else "disabled"))
                if (enabled && effort != ThinkingEffort.ON) body.put("reasoning_effort", level)
            }
            ReasoningDialect.QWEN -> body.put("enable_thinking", enabled)
            ReasoningDialect.OPENAI -> if (effort != ThinkingEffort.ON) body.put("reasoning_effort", if (!enabled) "none" else level)
            ReasoningDialect.OPENROUTER -> body.put("reasoning", JSONObject().put("enabled", enabled).apply {
                if (enabled && effort != ThinkingEffort.ON) put("effort", level)
            })
        }
    }
    override suspend fun complete(request: AiRequest): AiReply {
        val profile = request.settings.profiles.firstOrNull { it.id == request.settings.selectedProfileId }
            ?: throw AiException(ChatFailure.CONFIGURATION)
        if (request.settings.thinking != ThinkingEffort.OFF && profile.reasoning == ReasoningSupport.UNSUPPORTED) throw AiException(ChatFailure.CONFIGURATION)
        val messages = JSONArray()
        val deepSeekTools = request.tools.isNotEmpty() && URI(profile.baseUrl).host.equals("api.deepseek.com", true)
        fun appendExchange(exchange: ToolExchange) {
            val calls = JSONArray()
            exchange.calls.forEach { call -> calls.put(JSONObject().put("id", call.id).put("type", "function")
                .put("function", JSONObject().put("name", call.name).put("arguments", call.arguments))) }
            val assistant = JSONObject().put("role", "assistant").put("content", exchange.assistantText.ifBlank { null } ?: JSONObject.NULL)
                .put("tool_calls", calls)
            if (deepSeekTools) assistant.put("reasoning_content", exchange.reasoning ?: "")
            messages.put(assistant)
            exchange.results.forEach { result -> messages.put(JSONObject().put("role", "tool").put("tool_call_id", result.callId).put("content", result.content)) }
        }
        request.messages.forEach { message ->
            val replayTrace = deepSeekTools && message.provider == profile.providerId && (message.requestedModel ?: message.model) == profile.model
            if (replayTrace) message.toolExchanges.forEach(::appendExchange)
            val wire = JSONObject().put("role", message.role.name.lowercase(Locale.ROOT))
                .put("content", if (replayTrace) message.text else message.contextText())
            if (deepSeekTools && message.role == ChatRole.ASSISTANT) wire.put("reasoning_content", if (replayTrace) message.reasoningText ?: "" else "")
            messages.put(wire)
        }
        request.exchanges.forEach(::appendExchange)
        val body = JSONObject().put("model", profile.model).put("messages", messages).put("stream", profile.dialect == ReasoningDialect.QWEN)
        if (deepSeekTools || profile.explicitOff || request.settings.thinking != ThinkingEffort.OFF) thinking(body, profile, request.settings.thinking)
        if (request.tools.isNotEmpty()) {
            val tools = JSONArray()
            request.tools.forEach { tool -> tools.put(JSONObject().put("type", "function").put("function", JSONObject()
                .put("name", tool.name).put("description", tool.description).put("parameters", JSONObject(tool.parameters)))) }
            body.put("tools", tools).put("tool_choice", if (request.finishWithoutTools) "none" else "auto")
        }
        val json = try { httpRequest(profile, "/chat/completions", body) } catch (e: ReasoningRejected) { throw AiException(ChatFailure.REQUEST_REJECTED) }
        val choice = json.getJSONArray("choices").getJSONObject(0)
        val message = choice.getJSONObject("message")
        val calls = message.optJSONArray("tool_calls") ?: JSONArray()
        if (calls.length() > 8) throw AiException(ChatFailure.RESPONSE)
        val toolCalls = (0 until calls.length()).map { index ->
            val call = calls.getJSONObject(index)
            val function = call.getJSONObject("function")
            val id = call.getString("id")
            if (id.isBlank() || call.optString("type") != "function") throw AiException(ChatFailure.RESPONSE)
            AiToolCall(id, function.getString("name"), function.getString("arguments"))
        }
        val finish = choice.optString("finish_reason")
        if (finish != (if (toolCalls.isEmpty()) "stop" else "tool_calls")) throw AiException(ChatFailure.RESPONSE)
        if (toolCalls.isNotEmpty() && (request.tools.isEmpty() || request.finishWithoutTools)) throw AiException(ChatFailure.RESPONSE)
        val text = message.optString("content").takeUnless { it == "null" }.orEmpty()
        if (text.isBlank() && toolCalls.isEmpty()) throw AiException(ChatFailure.RESPONSE)
        return AiReply(text, profile.providerId, json.optString("model", profile.model), toolCalls,
            message.optString("reasoning_content").takeIf { it.isNotBlank() && it != "null" })
    }
    suspend fun models(profile: ModelProfile): List<RemoteModel> {
        val items = httpRequest(profile, "/models").getJSONArray("data")
        return (0 until items.length()).mapNotNull { index ->
            val item = items.getJSONObject(index)
            val id = item.optString("id").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val params = item.optJSONArray("supported_parameters")
            val levels = item.optJSONObject("effort")?.optJSONArray("supported_levels")?.let { values ->
                (0 until values.length()).mapNotNull { index -> effort(values.optString(index)) }.filter { it != ThinkingEffort.OFF }.distinct()
            }
            val reasoning = when {
                levels?.isNotEmpty() == true -> ReasoningSupport.SUPPORTED
                item.has("supports_reasoning") -> if (item.optBoolean("supports_reasoning")) ReasoningSupport.SUPPORTED else ReasoningSupport.UNSUPPORTED
                params != null && (0 until params.length()).any { params.optString(it) in listOf("reasoning", "reasoning_effort") } -> ReasoningSupport.SUPPORTED
                params != null && profile.dialect == ReasoningDialect.OPENROUTER -> ReasoningSupport.UNSUPPORTED
                else -> ReasoningSupport.UNKNOWN
            }
            RemoteModel(id, reasoning, if (reasoning == ReasoningSupport.UNKNOWN) CapabilitySource.UNKNOWN else CapabilitySource.METADATA, levels)
        }.distinctBy { it.id }
    }
    private fun effort(value: String): ThinkingEffort? = when (value.lowercase(Locale.ROOT)) {
        "none", "off" -> ThinkingEffort.OFF
        else -> ThinkingEffort.entries.firstOrNull { it.name.equals(value, true) }
    }
    private fun observedReasoning(json: JSONObject): Boolean {
        val message = json.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
        return listOf("reasoning_content", "reasoning").any { message.optString(it).let { text -> text.isNotBlank() && text != "null" } } ||
            message.optJSONArray("reasoning_details")?.length()?.let { it > 0 } == true ||
            json.optJSONObject("usage")?.optJSONObject("completion_tokens_details")?.optInt("reasoning_tokens", 0)?.let { it > 0 } == true
    }
    private fun testBody(profile: ModelProfile): JSONObject = JSONObject().put("model", profile.model)
        .put("stream", profile.dialect == ReasoningDialect.QWEN)
        .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", "Compute 17 * 23. Reply with the number.")))
        .put(if (profile.dialect == ReasoningDialect.OPENAI) "max_completion_tokens" else "max_tokens", 512)

    /** One user action discovers models and checks the selected model. Metadata avoids unnecessary probes. */
    suspend fun inspect(profile: ModelProfile, action: InspectionAction, token: String): ProfileInspection {
        val found = if (action == InspectionAction.CONNECTION || action == InspectionAction.MODELS) models(profile) else emptyList()
        if (action == InspectionAction.MODELS) return ProfileInspection(token, action, models = found)
        val selected = if (action == InspectionAction.CONNECTION) found.firstOrNull() ?: throw AiException(ChatFailure.RESPONSE)
            else RemoteModel(profile.model, profile.reasoning, profile.capabilitySource, profile.thinkingEfforts, profile.explicitOff)
        val current = profile.copy(model = selected.id)
        return try {
        // First verify ordinary generation independently of optional reasoning parameters.
        val baseline = httpRequest(current, "/chat/completions", testBody(current))
        baseline.getJSONArray("choices").getJSONObject(0).getJSONObject("message")
        val baselineReasoning = observedReasoning(baseline)
        val candidates = when (current.dialect) {
            ReasoningDialect.NONE -> emptyList()
            ReasoningDialect.QWEN -> listOf(ThinkingEffort.OFF, ThinkingEffort.ON)
            ReasoningDialect.DEEPSEEK -> listOf(ThinkingEffort.OFF) + (selected.thinkingEfforts ?: listOf(ThinkingEffort.LOW, ThinkingEffort.HIGH, ThinkingEffort.MAX))
            ReasoningDialect.OPENAI -> listOf(ThinkingEffort.OFF, ThinkingEffort.MINIMAL, ThinkingEffort.LOW, ThinkingEffort.MEDIUM, ThinkingEffort.HIGH, ThinkingEffort.XHIGH, ThinkingEffort.MAX)
            ReasoningDialect.OPENROUTER -> listOf(ThinkingEffort.OFF, ThinkingEffort.MINIMAL, ThinkingEffort.LOW, ThinkingEffort.MEDIUM, ThinkingEffort.HIGH, ThinkingEffort.XHIGH)
        }
        val toProbe = when {
            selected.reasoning == ReasoningSupport.UNSUPPORTED -> emptyList()
            selected.thinkingEfforts != null -> candidates.filter { it == ThinkingEffort.OFF }
            else -> candidates
        }
        var explicitlyUnsupported = false
        val gate = Semaphore(2)
        val probes = coroutineScope {
            toProbe.map { level -> async { gate.withPermit {
                if (explicitlyUnsupported && level != ThinkingEffort.OFF) return@withPermit level to false
                try {
                    val body = testBody(current)
                    thinking(body, current.copy(reasoning = ReasoningSupport.SUPPORTED), level)
                    val response = httpRequest(current, "/chat/completions", body)
                    val observed = observedReasoning(response)
                    level to if (level == ThinkingEffort.OFF) !observed else observed
                } catch (e: CancellationException) { throw e
                } catch (e: ReasoningRejected) {
                    if (level != ThinkingEffort.OFF) explicitlyUnsupported = true
                    level to false
                } catch (e: AiException) {
                    // Authentication, quota and transport failures are not capability conclusions.
                    if (e.failure != ChatFailure.REQUEST_REJECTED) throw e
                    level to false
                }
            } } }.awaitAll()
        }
        val verified = probes.filter { it.second }.map { it.first }.toMutableList()
        // An explicit server list confirms accepted levels even if reasoning is hidden from responses.
        if (selected.thinkingEfforts != null) {
            selected.thinkingEfforts.forEach { if (it !in verified) verified.add(it) }
        }
        if (verified.none { it != ThinkingEffort.OFF } && baselineReasoning) verified.add(ThinkingEffort.ON)
        if (verified.isEmpty()) verified.add(if (baselineReasoning) ThinkingEffort.ON else ThinkingEffort.OFF)
        val support = when {
            verified.any { it != ThinkingEffort.OFF } || selected.reasoning == ReasoningSupport.SUPPORTED -> ReasoningSupport.SUPPORTED
            selected.reasoning == ReasoningSupport.UNSUPPORTED || explicitlyUnsupported -> ReasoningSupport.UNSUPPORTED
            else -> ReasoningSupport.UNKNOWN
        }
        val checked = selected.copy(reasoning = support, source = if (selected.thinkingEfforts != null) CapabilitySource.METADATA else CapabilitySource.PROBE,
            thinkingEfforts = verified.distinct(), explicitOff = probes.any { it.first == ThinkingEffort.OFF && it.second }, checkedAt = System.currentTimeMillis())
        ProfileInspection(token, action, models = if (found.isEmpty()) emptyList() else found.map { if (it.id == checked.id) checked else it },
            connected = true, reasoning = support, selectedModel = checked)
        } catch (e: ReasoningRejected) {
            ProfileInspection(token, action, models = found, selectedModel = selected, failure = ChatFailure.REQUEST_REJECTED)
        } catch (e: AiException) {
            ProfileInspection(token, action, models = found, selectedModel = selected, failure = e.failure)
        } catch (e: org.json.JSONException) {
            ProfileInspection(token, action, models = found, selectedModel = selected, failure = ChatFailure.RESPONSE)
        }
    }
    private class ReasoningRejected : Exception()
}
