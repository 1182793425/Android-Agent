package com.agentlab.bex.layer01_execution.screen

import com.agentlab.bex.layer06_common.model.*
import org.json.*

/** 审计只保存有界决策元数据，不接收输入正文或图片。 */
internal class ScreenAuditTrail(private val records: RecordRepository) {
    private val counters = mutableMapOf<String, Int>()

    fun atCapacity(task: String) = (counters[task] ?: 0) >= 400

    suspend fun record(
        task: ScreenTaskState,
        action: String,
        source: String,
        locator: String,
        outcome: String,
        seen: ScreenObservation? = null,
        actualPackage: String? = null,
    ) {
        val eventNumber = counters[task.id] ?: 0
        if (eventNumber >= 400) return
        counters[task.id] = eventNumber + 1
        val json =
            JSONObject()
                .put("time", System.currentTimeMillis())
                .put("source", source)
                .put("action", action)
                .put("locator", locator)
                .put("outcome", outcome)
                .put("step", task.steps)
                .put("package", actualPackage ?: seen?.packageName.orEmpty())
                .put("version", seen?.version.orEmpty())
                .put("fingerprint", seen?.fingerprint.orEmpty())
        if (task.learn && (outcome == "INTENDED" || source == "human")) {
            val nodes =
                seen?.let { runCatching { JSONObject(it.json).optJSONArray("nodes") }.getOrNull() }
            val candidates = JSONArray()
            if (nodes != null)
                for (index in 0 until minOf(nodes.length(), 6)) {
                    val node = nodes.getJSONObject(index)
                    candidates.put(
                        JSONObject()
                            .put("resource", node.optString("resource").take(64))
                            .put("class", node.optString("class").take(64))
                            .put("clickable", node.optBoolean("clickable"))
                    )
                }
            json.put("candidates", candidates)
        }
        records.put(
            "screen-events:" + task.id,
            (eventNumber + 1).toString().padStart(5, '0'),
            json.toString(),
        )
    }
}
