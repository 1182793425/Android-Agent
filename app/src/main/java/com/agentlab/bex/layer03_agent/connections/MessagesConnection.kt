package com.agentlab.bex.layer03_agent.connections

import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer03_agent.connections.streaming.StreamingRequest
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONArray
import org.json.JSONObject

/** Anthropic Messages 协议：独立 system 字段、内容块及 tool_use/tool_result 转换。 */
class MessagesConnection : JsonProtocolConnection() {
    override val protocol = ConversationProtocol.ANTHROPIC_MESSAGES
    override val displayName = "Anthropic Messages"

    override suspend fun complete(request: AiRequest): AiReply {
        val profile = request.settings.profiles.firstOrNull { it.id == request.settings.selectedProfileId }
            ?: throw AiException(ChatFailure.CONFIGURATION)
        val messages = JSONArray()
        val system = request.messages.filter { it.role == ChatRole.SYSTEM }.joinToString("\n\n") { it.contextText() }
        request.messages.filter { it.role != ChatRole.SYSTEM }.forEach { message ->
            messages.put(JSONObject().put("role", message.role.name.lowercase()).put("content", message.contextText()))
        }
        request.exchanges.forEach { exchange ->
            val content = exchange.continuation?.let(::JSONArray) ?: throw AiException(ChatFailure.RESPONSE)
            messages.put(JSONObject().put("role", "assistant").put("content", content))
            messages.put(JSONObject().put("role", "user").put("content", JSONArray().apply {
                exchange.results.forEach { result -> put(JSONObject().put("type", "tool_result")
                    .put("tool_use_id", result.callId).put("content", result.content)) }
            }))
        }
        com.agentlab.bex.layer03_agent.connections.vision.VisionEncoding.append(messages, request.frames, ConversationProtocol.ANTHROPIC_MESSAGES)
        val body = JSONObject().put("model", profile.model).put("messages", messages).put("stream", false).put("max_tokens", 8192)
        if (system.isNotBlank()) body.put("system", system)
        if (request.settings.thinking != ThinkingEffort.OFF) body.put("thinking", JSONObject().put("type", "adaptive"))
        else if (profile.explicitOff) body.put("thinking", JSONObject().put("type", "disabled"))
        if (request.tools.isNotEmpty()) body.put("tools", JSONArray().apply {
            request.tools.forEach { tool -> put(JSONObject().put("name", tool.name).put("description", tool.description)
                .put("input_schema", JSONObject(tool.parameters))) }
        }).put("tool_choice", JSONObject().put("type", "auto"))
        ReasoningParameters.apply(body, profile, request.settings.thinking)
        val json = if (request.onProgress != null) StreamingRequest.execute(profile, "/messages", body, request.onProgress)
            else requestJson(profile, "/messages", body)
        val content = json.getJSONArray("content")
        val calls = mutableListOf<AiToolCall>()
        val text = StringBuilder()
        val reasoning = StringBuilder()
        for (index in 0 until content.length()) {
            val part = content.getJSONObject(index)
            when (part.optString("type")) {
                "text" -> text.append(part.getString("text"))
                "thinking" -> reasoning.append(part.optString("thinking"))
                "tool_use" -> calls.add(AiToolCall(part.getString("id"), part.getString("name"), part.getJSONObject("input").toString()))
            }
        }
        val stop = json.optString("stop_reason")
        if (calls.any { it.id.isBlank() || it.name.isBlank() } ||
            (calls.isEmpty() && stop !in setOf("end_turn", "stop_sequence")) || (calls.isNotEmpty() && stop != "tool_use") ||
            (calls.isNotEmpty() && request.tools.isEmpty()) || text.isBlank() && calls.isEmpty())
            throw AiException(ChatFailure.RESPONSE)
        val safeText = ProtocolTextGuard.sanitize(text.toString(), calls.isNotEmpty())
        return AiReply(safeText, profile.providerId, json.optString("model", profile.model), calls,
            reasoning.toString().takeIf { it.isNotBlank() }, content.toString(), cacheUsage = CacheUsageDecoder.read(json, protocol))
    }
}
