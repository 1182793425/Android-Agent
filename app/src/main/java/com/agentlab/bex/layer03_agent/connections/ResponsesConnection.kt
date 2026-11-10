package com.agentlab.bex.layer03_agent.connections

import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer03_agent.connections.streaming.StreamingRequest
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONArray
import org.json.JSONObject

/** OpenAI Responses 协议，兼容实现通过连接地址配置，不按厂商另建适配器。 */
class ResponsesConnection : JsonProtocolConnection() {
    override val protocol = ConversationProtocol.OPENAI_RESPONSES
    override val displayName = "OpenAI Responses"

    override suspend fun complete(request: AiRequest): AiReply {
        val profile = request.settings.profiles.firstOrNull { it.id == request.settings.selectedProfileId }
            ?: throw AiException(ChatFailure.CONFIGURATION)
        val input = JSONArray()
        request.messages.forEach { message ->
            input.put(JSONObject().put("role", message.role.name.lowercase()).put("content", message.contextText()))
        }
        request.exchanges.forEach { exchange ->
            // 保留本轮完整 output，包括工具调用与加密推理项；不将其写入数据库。
            val output = exchange.continuation?.let(::JSONArray) ?: throw AiException(ChatFailure.RESPONSE)
            for (index in 0 until output.length()) input.put(output.getJSONObject(index))
            exchange.results.forEach { result -> input.put(JSONObject().put("type", "function_call_output")
                .put("call_id", result.callId).put("output", result.content)) }
        }
        com.agentlab.bex.layer03_agent.connections.vision.VisionEncoding.append(input, request.frames, ConversationProtocol.OPENAI_RESPONSES)
        val body = JSONObject().put("model", profile.model).put("input", input).put("stream", false)
            .put("store", false).put("include", JSONArray().put("reasoning.encrypted_content")).put("max_output_tokens", 8192)
        val effort = request.settings.thinking
        if (effort != ThinkingEffort.OFF || profile.explicitOff) {
            body.put("reasoning", JSONObject().apply {
                if (effort != ThinkingEffort.ON) put("effort", if (effort == ThinkingEffort.OFF) "none" else effort.name.lowercase())
            })
        }
        if (request.tools.isNotEmpty()) body.put("tools", JSONArray().apply {
            request.tools.forEach { tool -> put(JSONObject().put("type", "function").put("name", tool.name)
                .put("description", tool.description).put("parameters", JSONObject(tool.parameters)).put("strict", false)) }
        }).put("tool_choice", "auto")
        ReasoningParameters.apply(body, profile, request.settings.thinking)
        val json = if (request.onProgress != null) StreamingRequest.execute(profile, "/responses", body, request.onProgress)
            else requestJson(profile, "/responses", body)
        if (json.optString("status") != "completed" || json.has("error") && !json.isNull("error")) throw AiException(ChatFailure.RESPONSE)
        val output = json.getJSONArray("output")
        val calls = mutableListOf<AiToolCall>()
        val text = StringBuilder()
        val reasoning = StringBuilder()
        for (index in 0 until output.length()) {
            val item = output.getJSONObject(index)
            when (item.optString("type")) {
                "function_call" -> calls.add(AiToolCall(item.getString("call_id"), item.getString("name"), item.getString("arguments")))
                "message" -> {
                    val content = item.getJSONArray("content")
                    for (pos in 0 until content.length()) {
                        val part = content.getJSONObject(pos)
                        if (part.optString("type") == "output_text") text.append(part.getString("text"))
                        if (part.optString("type") == "refusal") text.append(part.optString("refusal"))
                    }
                }
                "reasoning" -> item.optJSONArray("summary")?.let { summary ->
                    for (pos in 0 until summary.length()) reasoning.append(summary.getJSONObject(pos).optString("text"))
                }
            }
        }
        if (calls.any { it.id.isBlank() || it.name.isBlank() } ||
            calls.isNotEmpty() && request.tools.isEmpty() || text.isBlank() && calls.isEmpty())
            throw AiException(ChatFailure.RESPONSE)
        val safeText = ProtocolTextGuard.sanitize(text.toString(), calls.isNotEmpty())
        return AiReply(safeText, profile.providerId, json.optString("model", profile.model), calls,
            reasoning.toString().takeIf { it.isNotBlank() }, output.toString(), cacheUsage = CacheUsageDecoder.read(json, protocol))
    }
}
