package com.agentlab.bex.layer07_storage

import com.agentlab.bex.layer05_common.model.*
import org.json.JSONArray
import org.json.JSONObject

internal object ChatEvidenceJson {
    fun readWeb(array: JSONArray?): List<WebEvidence> = if (array == null) emptyList() else (0 until array.length()).map { index ->
        val item = array.getJSONObject(index)
        val sources = item.optJSONArray("sources") ?: JSONArray()
        WebEvidence(item.getString("tool"), item.getString("arguments"), item.getString("result"),
            (0 until sources.length()).map { source -> sources.getJSONObject(source).let { WebReference(it.getString("title"), it.getString("url")) } },
            item.optBoolean("failed"), item.optLong("receivedAt"))
    }
    fun writeWeb(values: List<WebEvidence>): JSONArray = JSONArray().apply {
        values.forEach { item ->
            val sources = JSONArray()
            item.sources.forEach { sources.put(JSONObject().put("title", it.title).put("url", it.url)) }
            put(JSONObject().put("tool", item.tool).put("arguments", item.arguments).put("result", item.result)
                .put("sources", sources).put("failed", item.failed).put("receivedAt", item.receivedAt))
        }
    }
    fun readTrace(array: JSONArray?): List<ToolExchange> = if (array == null) emptyList() else (0 until array.length()).map { index ->
        val item = array.getJSONObject(index)
        val calls = item.getJSONArray("calls")
        val results = item.getJSONArray("results")
        ToolExchange((0 until calls.length()).map { position -> calls.getJSONObject(position).let {
            ToolCall(it.getString("id"), it.getString("name"), it.getString("arguments"))
        } }, (0 until results.length()).map { position -> results.getJSONObject(position).let {
            ToolResult(it.getString("callId"), it.getString("content"))
        } }, item.optString("text"), item.optString("reasoning").takeIf { it.isNotEmpty() })
    }
    fun writeTrace(values: List<ToolExchange>): JSONArray = JSONArray().apply {
        values.forEach { item ->
            val calls = JSONArray()
            val results = JSONArray()
            item.calls.forEach { calls.put(JSONObject().put("id", it.id).put("name", it.name).put("arguments", it.arguments)) }
            item.results.forEach { results.put(JSONObject().put("callId", it.callId).put("content", it.content)) }
            put(JSONObject().put("calls", calls).put("results", results).put("text", item.assistantText).put("reasoning", item.reasoning ?: ""))
        }
    }
}
