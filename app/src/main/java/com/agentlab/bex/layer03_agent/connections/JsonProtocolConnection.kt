package com.agentlab.bex.layer03_agent.connections

import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer06_common.network.HttpTransport
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext

/** 原生 JSON 协议共用的传输、模型目录和检测流程，具体消息格式由子类实现。 */
abstract class JsonProtocolConnection : AiConnection {
    override val supportsToolCalls = true

    protected suspend fun requestJson(profile: ModelProfile, path: String, body: JSONObject? = null): JSONObject {
        if (!ConnectionValidation.valid(profile, requireModel = body != null) || profile.protocol != protocol)
            throw AiException(ChatFailure.CONFIGURATION)
        return suspendCancellableCoroutine { continuation ->
            val registered = AtomicReference<AutoCloseable?>()
            continuation.invokeOnCancellation { runCatching { registered.get()?.close() } }
            Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
                if (!continuation.isActive) return@Runnable
                continuation.resumeWith(runCatching {
                    try {
                        val headers = if (protocol == ConversationProtocol.ANTHROPIC_MESSAGES)
                            mapOf("x-api-key" to profile.apiKey, "anthropic-version" to profile.anthropicVersion)
                        else mapOf("Authorization" to "Bearer ${profile.apiKey}")
                        val response = HttpTransport.request(ConnectionValidation.endpoint(profile, path),
                            if (body == null) "GET" else "POST", headers + mapOf("Content-Type" to "application/json", "Accept" to "application/json"),
                            body?.toString(), register = { close ->
                                val closed = AtomicBoolean(false)
                                val resource = AutoCloseable { if (closed.compareAndSet(false, true)) close() }
                                registered.set(resource)
                                if (!continuation.isActive) { resource.close(); throw CancellationException() }
                                resource
                            }, checkActive = { if (!continuation.isActive) throw CancellationException() }, readTimeoutMillis = 90_000)
                        if (response.status !in 200..299) throw AiException(when (response.status) {
                            401, 403 -> ChatFailure.AUTHENTICATION
                            402, 429 -> ChatFailure.RATE_LIMIT
                            413 -> ChatFailure.CONTEXT_LIMIT
                            400, 404, 405, 422 -> ChatFailure.REQUEST_REJECTED
                            else -> ChatFailure.NETWORK
                        }, httpStatus = response.status)
                        JSONObject(response.body)
                    } catch (e: IOException) { throw AiException(ChatFailure.NETWORK)
                    } catch (e: org.json.JSONException) { throw AiException(ChatFailure.RESPONSE) }
                })
            })
        }
    }

    private suspend fun models(profile: ModelProfile): List<RemoteModel> {
        val found = mutableListOf<RemoteModel>()
        val cursors = mutableSetOf<String>()
        var cursor: String? = null
        repeat(20) {
            val path = if (protocol == ConversationProtocol.ANTHROPIC_MESSAGES)
                "/models?limit=100" + (cursor?.let { "&after_id=" + URLEncoder.encode(it, "UTF-8") } ?: "") else "/models"
            val json = requestJson(profile, path)
            val items = json.getJSONArray("data")
            for (index in 0 until items.length()) {
                val item = items.getJSONObject(index)
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                found.add(RemoteModel(id))
            }
            require(found.size <= 2000) { "模型目录超过上限" }
            if (!json.optBoolean("has_more")) return found.distinctBy { it.id }
            cursor = json.optString("last_id").takeIf { it.isNotBlank() } ?: throw AiException(ChatFailure.RESPONSE)
            if (!cursors.add(cursor!!)) throw AiException(ChatFailure.RESPONSE)
        }
        throw AiException(ChatFailure.RESPONSE)
    }

    /** 检测始终使用当前所选协议，不因厂商名称或模型 ID 推断协议和能力。 */
    override suspend fun inspect(profile: ModelProfile, action: InspectionAction, token: String): ProfileInspection {
        val found = if (action != InspectionAction.REASONING) try { models(profile) } catch (e: AiException) {
            if (action != InspectionAction.CONNECTION || profile.model.isBlank() || e.failure != ChatFailure.REQUEST_REJECTED) throw e
            emptyList()
        } else emptyList()
        if (action == InspectionAction.MODELS) return ProfileInspection(token, action, models = found)
        val selected = found.firstOrNull { it.id == profile.model }
            ?: profile.model.takeIf { it.isNotBlank() }?.let { RemoteModel(it) }
            ?: found.firstOrNull() ?: throw AiException(ChatFailure.CONFIGURATION)
        val current = profile.copy(model = selected.id)
        suspend fun probe(level: ThinkingEffort, explicit: Boolean = false): AiReply {
            val connection = current.copy(explicitOff = explicit)
            return complete(AiRequest(listOf(ChatMessage(role = ChatRole.USER, text = "Compute 17 * 23. Reply with the number.")),
                AiSettings(thinking = level).selectProfile(listOf(connection), connection.id).copy(thinking = level)))
        }
        return try {
            val baseline = probe(ThinkingEffort.OFF)
            val verified = mutableListOf<ThinkingEffort>()
            val candidates = if (current.customReasoning || protocol == ConversationProtocol.ANTHROPIC_MESSAGES) listOf(ThinkingEffort.OFF, ThinkingEffort.ON)
                else listOf(ThinkingEffort.OFF, ThinkingEffort.LOW, ThinkingEffort.MEDIUM, ThinkingEffort.HIGH)
            for (level in candidates) {
                try {
                    val reply = probe(level, explicit = level == ThinkingEffort.OFF)
                    if ((level == ThinkingEffort.OFF) != observedReasoning(reply)) verified.add(level)
                } catch (e: CancellationException) { throw e
                } catch (e: AiException) {
                    if (e.failure !in setOf(ChatFailure.REQUEST_REJECTED, ChatFailure.RESPONSE)) throw e
                }
            }
            if (verified.none { it != ThinkingEffort.OFF } && observedReasoning(baseline)) verified.add(ThinkingEffort.ON)
            if (verified.isEmpty()) verified.add(if (observedReasoning(baseline)) ThinkingEffort.ON else ThinkingEffort.OFF)
            val support = if (verified.any { it != ThinkingEffort.OFF }) ReasoningSupport.SUPPORTED else ReasoningSupport.UNKNOWN
            val checked = selected.copy(reasoning = support, source = CapabilitySource.PROBE,
                thinkingEfforts = verified.distinct(), explicitOff = ThinkingEffort.OFF in verified, checkedAt = System.currentTimeMillis())
            ProfileInspection(token, action, models = found.map { if (it.id == checked.id) checked else it },
                connected = true, reasoning = support, selectedModel = checked)
        } catch (e: AiException) {
            ProfileInspection(token, action, models = found, selectedModel = selected, failure = e.failure)
        }
    }

    private fun observedReasoning(reply: AiReply): Boolean {
        if (!reply.reasoning.isNullOrBlank()) return true
        val items = reply.continuation?.let(::JSONArray) ?: return false
        return (0 until items.length()).any { items.getJSONObject(it).optString("type") in setOf("reasoning", "thinking", "redacted_thinking") }
    }
}
