package com.agentlab.bex.layer03_agent.connections.streaming

import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer06_common.model.ChatFailure
import com.agentlab.bex.layer06_common.model.TraceKind
import org.json.JSONArray
import org.json.JSONObject

/** 按内容块聚合 Messages 增量，保留思考签名，仅在块结束时解析工具 JSON。 */
internal class MessagesStream(private val progress: ((AiProgress) -> Unit)?) : StreamDecoder {
    private val publisher = StreamProgressPublisher(progress)
    private var message: JSONObject? = null
    private val blocks = sortedMapOf<Int, JSONObject>()
    private val inputs = mutableMapOf<Int, StringBuilder>()
    private val fields = mutableMapOf<Pair<Int, String>, StringBuilder>()
    private val closed = mutableSetOf<Int>()
    private var stopped = false

    override fun accept(data: String): Boolean {
        val event = JSONObject(data)
        when (event.optString("type")) {
            "error" -> throw AiException(ChatFailure.RESPONSE)
            "message_start" -> {
                if (message != null) throw AiException(ChatFailure.RESPONSE)
                message = event.getJSONObject("message")
            }
            "content_block_start" -> {
                val index = event.getInt("index")
                if (message == null || index < 0 || blocks.containsKey(index)) throw AiException(ChatFailure.RESPONSE)
                blocks[index] = event.getJSONObject("content_block")
                val block = blocks.getValue(index)
                when (block.optString("type")) {
                    "text" -> publisher.append(TraceKind.TEXT, block.optString("text"))
                    "thinking" -> publisher.append(TraceKind.THINKING, block.optString("thinking"))
                }
                if (block.optString("type") in setOf("text", "thinking")) publish()
            }
            "content_block_delta" -> {
                val index = event.getInt("index")
                val block = blocks[index] ?: throw AiException(ChatFailure.RESPONSE)
                if (index in closed) throw AiException(ChatFailure.RESPONSE)
                val delta = event.getJSONObject("delta")
                when (delta.optString("type")) {
                    "text_delta" -> append(index, block, "text", delta.getString("text"))
                    "thinking_delta" -> append(index, block, "thinking", delta.getString("thinking"))
                    "signature_delta" -> append(index, block, "signature", delta.getString("signature"))
                    "input_json_delta" -> inputs.getOrPut(index) { StringBuilder() }.append(delta.getString("partial_json"))
                }
                if (delta.optString("type") in setOf("text_delta", "thinking_delta")) publish()
            }
            "content_block_stop" -> {
                val index = event.getInt("index")
                val block = blocks[index] ?: throw AiException(ChatFailure.RESPONSE)
                if (!closed.add(index)) throw AiException(ChatFailure.RESPONSE)
                inputs[index]?.let { block.put("input", JSONObject(it.toString())) }
                fields.filterKeys { it.first == index }.forEach { (key, value) -> block.put(key.second, value.toString()) }
                fields.keys.removeAll { it.first == index }
            }
            "message_delta" -> {
                val target = message ?: throw AiException(ChatFailure.RESPONSE)
                val delta = event.getJSONObject("delta")
                delta.keys().forEach { target.put(it, delta.get(it)) }
                event.optJSONObject("usage")?.let { latest ->
                    val usage = target.optJSONObject("usage") ?: JSONObject()
                    latest.keys().forEach { usage.put(it, latest.get(it)) }
                    target.put("usage", usage)
                }
            }
            "message_stop" -> {
                if (message == null || closed.size != blocks.size) throw AiException(ChatFailure.RESPONSE)
                stopped = true
                return false
            }
        }
        return true
    }

    private fun append(index: Int, block: JSONObject, field: String, text: String) {
        when (field) {
            "text" -> publisher.append(TraceKind.TEXT, text)
            "thinking" -> publisher.append(TraceKind.THINKING, text)
        }
        fields.getOrPut(index to field) { StringBuilder(block.optString(field)) }.append(text)
    }
    private fun publish(force: Boolean = false) {
        fun content(type: String, field: String) = buildString {
            blocks.forEach { (index, block) -> if (block.optString("type") == type)
                append(fields[index to field] ?: block.optString(field)) }
        }
        publisher.publish({ content("text", "text") }, { content("thinking", "thinking") }, force)
    }

    override fun finish(): JSONObject {
        if (!stopped) throw AiException(ChatFailure.RESPONSE)
        publish(force = true)
        return (message ?: throw AiException(ChatFailure.RESPONSE)).put("content", JSONArray(blocks.values.toList()))
    }
}
