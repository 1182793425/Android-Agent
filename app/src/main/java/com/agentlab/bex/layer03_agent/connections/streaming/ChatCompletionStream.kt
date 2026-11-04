package com.agentlab.bex.layer03_agent.connections.streaming

import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer06_common.model.ChatFailure
import com.agentlab.bex.layer06_common.model.TraceKind
import org.json.JSONArray
import org.json.JSONObject

/** 合并 Chat Completions 的文本、思考与按 index 分片的函数调用。 */
internal class ChatCompletionStream(private var model: String, private val progress: ((AiProgress) -> Unit)?) : StreamDecoder {
    private val publisher = StreamProgressPublisher(progress)
    private val text = StringBuilder()
    private val reasoning = StringBuilder()
    private val calls = sortedMapOf<Int, JSONObject>()
    private var stop = ""
    private var done = false
    private var usage: JSONObject? = null

    override fun accept(data: String): Boolean {
        if (data == "[DONE]") { done = true; return false }
        val chunk = JSONObject(data)
        if (chunk.has("error")) throw AiException(ChatFailure.RESPONSE)
        chunk.optJSONObject("usage")?.let { usage = it }
        chunk.optString("model").takeIf { it.isNotBlank() }?.let { model = it }
        val choice = chunk.optJSONArray("choices")?.optJSONObject(0) ?: return true
        if (choice.optInt("index", 0) != 0) throw AiException(ChatFailure.RESPONSE)
        val delta = choice.optJSONObject("delta")
        val beforeText = text.length
        val beforeReasoning = reasoning.length
        delta?.optString("content")?.takeUnless { it == "null" }?.let { text.append(it); publisher.append(TraceKind.TEXT, it) }
        delta?.optString("reasoning_content")?.takeUnless { it == "null" }?.let { reasoning.append(it); publisher.append(TraceKind.THINKING, it) }
        delta?.optJSONArray("tool_calls")?.let { fragments ->
            for (index in 0 until fragments.length()) {
                val part = fragments.getJSONObject(index)
                val position = part.getInt("index")
                if (position !in 0..7) throw AiException(ChatFailure.RESPONSE)
                val call = calls.getOrPut(position) { JSONObject().put("type", "function")
                    .put("function", JSONObject().put("name", "").put("arguments", "")) }
                part.optString("id").takeIf { it.isNotBlank() }?.let {
                    if (call.has("id") && call.getString("id") != it) throw AiException(ChatFailure.RESPONSE)
                    call.put("id", it)
                }
                val function = call.getJSONObject("function")
                part.optJSONObject("function")?.let { fragment ->
                    for (field in listOf("name", "arguments")) if (!fragment.isNull(field))
                        function.put(field, function.optString(field) + fragment.getString(field))
                }
            }
        }
        choice.optString("finish_reason").takeIf { it.isNotEmpty() && it != "null" }?.let { stop = it }
        if (beforeText != text.length || beforeReasoning != reasoning.length) publisher.publish({ text.toString() }, { reasoning.toString() })
        return true
    }

    override fun finish(): JSONObject {
        if (!done || stop.isEmpty()) throw AiException(ChatFailure.RESPONSE)
        publisher.publish({ text.toString() }, { reasoning.toString() }, force = true)
        return JSONObject().put("model", model).put("choices", JSONArray().put(JSONObject().put("finish_reason", stop)
            .put("message", JSONObject().put("content", text.toString()).put("reasoning_content", reasoning.toString())
                .put("tool_calls", JSONArray(calls.values.toList())))))
            .apply { usage?.let { put("usage", it) } }
    }
}
