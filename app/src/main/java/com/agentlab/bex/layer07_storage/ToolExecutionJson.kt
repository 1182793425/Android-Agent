package com.agentlab.bex.layer07_storage

import com.agentlab.bex.layer06_common.model.*
import org.json.JSONArray
import org.json.JSONObject

/** 只保存终态与安全的进度元信息；旧消息缺少此字段时按空列表读取。 */
internal object ToolExecutionJson {
    fun write(values: List<ToolExecutionStatus>) = JSONArray().apply {
        values.filterNot { it.active }.forEach { status ->
            put(JSONObject().put("call", status.callId).put("tool", status.toolId).put("operation", status.operation)
                .put("type", status.type.name).put("kind", status.display.kind.name).put("name", status.display.name)
                .put("invocation", status.invocation).put("phase", status.phase.name).put("step", status.progress.step.name).put("elapsed", status.elapsedMs)
                .put("completed", status.progress.completed).put("total", status.progress.total).put("unit", status.progress.unit.name)
                .put("error", status.errorCode))
        }
    }
    fun read(values: JSONArray?): List<ToolExecutionStatus> = if (values == null) emptyList() else
        (maxOf(0, values.length() - 2048) until values.length()).mapNotNull { index -> runCatching {
            val item = values.getJSONObject(index)
            ToolExecutionStatus(item.getString("call"), item.getString("tool"), item.getString("operation"),
                CapabilityType.valueOf(item.getString("type")),
                ToolExecutionDescriptor(ToolDisplayKind.valueOf(item.getString("kind")), item.optString("name")),
                ToolExecutionPhase.valueOf(item.getString("phase")), ToolProgress(ToolProgressStep.valueOf(item.getString("step")),
                    if (item.isNull("completed")) null else item.getLong("completed"),
                    if (item.isNull("total")) null else item.getLong("total"),
                    runCatching { ToolProgressUnit.valueOf(item.optString("unit")) }.getOrDefault(ToolProgressUnit.UNITS)), item.optLong("elapsed"),
                item.optString("error").takeIf { it.isNotBlank() && it != "null" }, item.optInt("invocation", 1).coerceAtLeast(1))
                .takeUnless { it.active }
        }.getOrNull() }
}
