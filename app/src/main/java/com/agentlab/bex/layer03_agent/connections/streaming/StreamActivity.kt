package com.agentlab.bex.layer03_agent.connections.streaming

import com.agentlab.bex.layer06_common.model.ConversationProtocol
import org.json.JSONObject

/** 只将正文、推理或工具块推进视为活动；SSE注释、ping及空增量不能续命。 */
internal object StreamActivity {
    fun meaningful(data: String, protocol: ConversationProtocol): Boolean {
        if (data == "[DONE]") return false
        val event = runCatching { JSONObject(data) }.getOrNull() ?: return false
        return when (protocol) {
            ConversationProtocol.OPENAI_CHAT_COMPLETIONS -> {
                val delta = event.optJSONArray("choices")?.optJSONObject(0)?.optJSONObject("delta")
                (delta?.let { node -> listOf("content", "reasoning_content").any {
                    !node.isNull(it) && node.optString(it).isNotEmpty()
                } } ?: false) || (delta?.optJSONArray("tool_calls")?.length() ?: 0) > 0
            }
            ConversationProtocol.OPENAI_RESPONSES -> event.optString("type") in setOf(
                "response.output_text.delta", "response.reasoning_summary_text.delta",
                "response.function_call_arguments.delta", "response.output_item.added", "response.output_item.done",
            ) && (event.optString("delta").isNotEmpty() || event.has("item"))
            ConversationProtocol.ANTHROPIC_MESSAGES -> when (event.optString("type")) {
                "content_block_start", "content_block_stop" -> true
                "content_block_delta" -> event.optJSONObject("delta")?.let {
                    listOf("text", "thinking", "signature", "partial_json").any { key ->
                        !it.isNull(key) && it.optString(key).isNotEmpty()
                    }
                } == true
                else -> false
            }
        }
    }
}
