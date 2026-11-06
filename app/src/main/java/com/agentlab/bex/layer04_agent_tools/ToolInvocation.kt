package com.agentlab.bex.layer04_agent_tools

import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject
import org.json.JSONArray

typealias ToolApproval = suspend (ToolContext, String, Map<String, String>, List<ConfirmationChoice>) -> String?

/** 仅共享参数与一次性确认机制，不分发具体业务操作。 */
open class ToolInvocation(val call: ToolCall, val context: ToolContext, val approve: ToolApproval = { _, _, _, _ -> null }) {
    val args = JSONObject(call.arguments)
    fun validate(definition: ToolDefinition) {
        val schema = JSONObject(definition.parameters)
        val properties = schema.getJSONObject("properties")
        require(args.keys().asSequence().all { properties.has(it) }) { "UNKNOWN_ARGUMENT" }
        val required = schema.getJSONArray("required")
        for (index in 0 until required.length()) require(args.has(required.getString(index)) && !args.isNull(required.getString(index))) { "MISSING_ARGUMENT" }
        args.keys().asSequence().forEach { key ->
            val field = properties.getJSONObject(key)
            when (field.optString("type")) {
                "string" -> text(key, field.optInt("maxLength", 4000))
                "integer" -> number(key, field.optLong("minimum", Long.MIN_VALUE), field.optLong("maximum", Long.MAX_VALUE))
            }
        }
    }
    fun text(key: String, max: Int, required: Boolean = false): String {
        if (!args.has(key) && !required) return ""
        return (args.get(key) as? String)?.also {
            require(it.length <= max && (!required || it.isNotBlank())) { "INVALID_ARGUMENT: $key" }
        } ?: throw IllegalArgumentException("$key 必须是字符串")
    }
    fun number(key: String, min: Long, max: Long): Long {
        val value = args.get(key) as? Number ?: throw IllegalArgumentException("$key 必须为整数")
        val d = value.toDouble()
        require(d.isFinite() && d % 1 == 0.0 && d >= min && d <= max && value.toLong() in min..max) { "INVALID_ARGUMENT: $key" }
        return value.toLong()
    }
    fun integer(value: Any, min: Int, max: Int): Int {
        require(value is Number && value.toDouble().isFinite() && value.toDouble() % 1 == 0.0 && value.toDouble() in min.toDouble()..max.toDouble())
        return (value as Number).toInt()
    }
    suspend fun approved(fields: Map<String, String>) = approve(context, call.name, fields, emptyList()) != null
    fun declined() = JSONObject().put("error", "USER_DECLINED").put("failed", true).put("executed", false)
        .put("message", "用户拒绝或未授权，未执行，不要重试。").toString()
    fun result(status: String, verified: Boolean) = JSONObject().put("status", status).put("verified", verified)
}

/** 构造单个操作的规范参数描述，不包含业务路由。 */
fun operationDefinition(name: String, description: String, properties: String, required: List<String> = emptyList()) =
    ToolDefinition(name, description, JSONObject().put("type", "object").put("properties", JSONObject(properties))
        .put("required", JSONArray(required)).put("additionalProperties", false).toString())
