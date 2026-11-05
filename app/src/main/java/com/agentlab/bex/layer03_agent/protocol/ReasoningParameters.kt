package com.agentlab.bex.layer03_agent.protocol

import com.agentlab.bex.layer06_common.model.customReasoning
import com.agentlab.bex.layer06_common.model.ModelProfile
import com.agentlab.bex.layer06_common.model.ThinkingEffort
import org.json.JSONObject

/** 连接可声明思考开关的参数对象，新增兼容服务无需增加厂商枚举。 */
object ReasoningParameters {
    private val reserved = setOf("model", "messages", "input", "system", "tools", "tool_choice", "stream",
        "store", "include", "previous_response_id", "conversation", "api_key", "headers")
    private fun parse(value: String): JSONObject {
        require(value.length <= 4096)
        if (value.isBlank()) return JSONObject()
        // 限定深度，避免配置输入消耗 JSON 解析栈。
        var depth = 0
        var quoted = false
        var escaped = false
        value.forEach { c ->
            if (escaped) escaped = false
            else if (quoted && c == '\\') escaped = true
            else if (c == '"') quoted = !quoted
            else if (!quoted) when (c) {
                '{', '[' -> { depth++; require(depth <= 8) }
                '}', ']' -> depth--
            }
        }
        return JSONObject(value).also { json ->
            require(json.length() <= 16 && json.keys().asSequence().none { it in reserved })
        }
    }
    fun valid(profile: ModelProfile) = runCatching { parse(profile.reasoningOn); parse(profile.reasoningOff) }.isSuccess
    fun apply(body: JSONObject, profile: ModelProfile, effort: ThinkingEffort) {
        if (!profile.customReasoning) return
        listOf("thinking", "reasoning", "reasoning_effort", "enable_thinking").forEach(body::remove)
        val parameters = parse(if (effort == ThinkingEffort.OFF) profile.reasoningOff else profile.reasoningOn)
        parameters.keys().forEach { key -> body.put(key, parameters.get(key)) }
    }
}
