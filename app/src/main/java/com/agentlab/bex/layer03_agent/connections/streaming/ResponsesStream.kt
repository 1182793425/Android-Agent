package com.agentlab.bex.layer03_agent.connections.streaming

import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer06_common.model.ChatFailure
import com.agentlab.bex.layer06_common.model.TraceKind
import org.json.JSONObject

/** 展示增量正文，最终以 completed 的完整 output 保存工具调用和加密推理续接。 */
internal class ResponsesStream(private val progress: ((AiProgress) -> Unit)?) : StreamDecoder {
    private val publisher = StreamProgressPublisher(progress)
    private val text = StringBuilder()
    private val reasoning = StringBuilder()
    private var result: JSONObject? = null

    override fun accept(data: String): Boolean {
        val event = JSONObject(data)
        when (event.optString("type")) {
            "error", "response.failed", "response.incomplete" -> throw AiException(ChatFailure.RESPONSE)
            "response.output_text.delta", "response.refusal.delta" -> {
                text.append(event.getString("delta")); publisher.append(TraceKind.TEXT, event.getString("delta")); publish()
            }
            "response.reasoning_summary_text.delta" -> {
                reasoning.append(event.getString("delta")); publisher.append(TraceKind.THINKING, event.getString("delta")); publish()
            }
            "response.completed" -> {
                result = event.getJSONObject("response")
                return false
            }
        }
        return true
    }

    private fun publish() { publisher.publish({ text.toString() }, { reasoning.toString() }) }
    override fun finish(): JSONObject {
        val completed = result ?: throw AiException(ChatFailure.RESPONSE)
        publisher.publish({ text.toString() }, { reasoning.toString() }, force = true)
        return completed
    }
}
