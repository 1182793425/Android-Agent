package com.agentlab.bex.layer04_agent_tools

import com.agentlab.bex.layer06_common.model.AiSettings
import org.json.JSONArray
import org.json.JSONObject

/** 展示通道独立于执行参数；递归遮蔽凭据字段并限制展示长度。 */
object ToolInvocationPreview {
    private val sensitive = Regex("(?i)key|token|secret|password|authorization|cookie|headers|credential")
    fun format(arguments: String): String = runCatching {
        fun clean(value: Any?, depth: Int): Any? {
            if (depth > 16) return "…"
            return when (value) {
                is JSONObject -> JSONObject().apply { value.keys().forEach { key ->
                    put(key, if (sensitive.containsMatchIn(key)) "[redacted]" else clean(value.opt(key), depth + 1))
                } }
                is JSONArray -> JSONArray().apply { for (i in 0 until minOf(value.length(), 128)) put(clean(value.opt(i), depth + 1)) }
                else -> value
            }
        }
        (clean(JSONObject(arguments.take(12_000)), 0) as JSONObject).toString(2)
    }.getOrDefault("{}").take(12_000)
    fun sanitize(text: String, settings: AiSettings, limit: Int = 12_000): String {
        val secrets = settings.profiles.map { it.apiKey } + settings.webSearch.sources.map { it.apiKey } +
            settings.capabilities.flatMap { config -> runCatching {
                val headers = JSONObject(config.headers)
                headers.keys().asSequence().map { headers.optString(it) }.toList()
            }.getOrDefault(emptyList()) }
        var safe = text.take(limit)
        secrets.filter { it.isNotBlank() }.sortedByDescending { it.length }.forEach { safe = safe.replace(it, "[redacted]") }
        safe = safe.replace(Regex("(?i)(bearer\\s+)[^\\s\\\"']+"), "$1[redacted]")
        safe = safe.replace(Regex("(?i)((?:api[_-]?key|token|secret|password|authorization)\\s*[:=]\\s*)[^\\s,;]+"), "$1[redacted]")
        return safe.take(limit)
    }
}
