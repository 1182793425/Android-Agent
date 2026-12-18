package com.agentlab.bex.layer07_storage

import com.agentlab.bex.layer06_common.model.ApprovalOutcome
import com.agentlab.bex.layer06_common.model.ApprovalRecord
import org.json.JSONArray
import org.json.JSONObject

/** 批准结论随消息落库，只保留结论、理由摘要与时间。 */
internal object ApprovalJson {
    private const val MAX_RECORDS = 32
    private const val MAX_DETAIL = 200

    fun write(records: List<ApprovalRecord>): JSONArray = JSONArray().apply {
        records.takeLast(MAX_RECORDS).forEach { record ->
            put(JSONObject().put("operation", record.operation).put("outcome", record.outcome.name)
                .put("detail", record.detail.take(MAX_DETAIL)).put("at", record.at))
        }
    }

    fun read(values: JSONArray?): List<ApprovalRecord> {
        if (values == null) return emptyList()
        return buildList {
            for (index in 0 until values.length()) {
                val item = values.optJSONObject(index) ?: continue
                val operation = item.optString("operation")
                if (operation.isBlank()) continue
                val outcome = runCatching { ApprovalOutcome.valueOf(item.optString("outcome")) }.getOrNull() ?: continue
                add(ApprovalRecord(operation, outcome, item.optString("detail").take(MAX_DETAIL),
                    item.optLong("at", 0L)))
            }
        }
    }
}
