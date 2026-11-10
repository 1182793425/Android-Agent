package com.agentlab.bex.layer07_storage

import com.agentlab.bex.layer06_common.model.*
import org.json.JSONArray
import org.json.JSONObject

/** 历史只保存可显示过程；没有记录的旧消息不推断精确顺序和耗时。 */
internal object ConversationTraceJson {
    fun write(nodes: List<ConversationTraceNode>) = JSONArray().apply { nodes.forEach {
        put(JSONObject().put("id", it.id).put("kind", it.kind.name).put("text", it.text)
            .put("callId", it.callId).put("final", it.finalAnswer))
    } }
    fun read(array: JSONArray?): List<ConversationTraceNode> = if (array == null) emptyList() else
        (0 until minOf(array.length(), 8192)).mapNotNull { index -> runCatching {
            val item = array.getJSONObject(index)
            ConversationTraceNode(item.getString("id"), TraceKind.valueOf(item.getString("kind")), item.optString("text"),
                item.optString("callId").takeIf { it.isNotBlank() && it != "null" }, item.optBoolean("final"))
        }.getOrNull() }.distinctBy { it.id }
}
