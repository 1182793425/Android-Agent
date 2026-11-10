package com.agentlab.bex.layer06_common.model

/** 只统计服务明确提供缓存读数的请求；缺失项不当作零命中。 */
data class CacheUsage(val inputTokens: Long = 0, val cachedTokens: Long = 0,
    val reportedRequests: Int = 0, val missingRequests: Int = 0) {
    operator fun plus(other: CacheUsage) = CacheUsage(inputTokens + other.inputTokens,
        cachedTokens + other.cachedTokens, reportedRequests + other.reportedRequests,
        missingRequests + other.missingRequests)
    val percent: Double? get() = if (reportedRequests > 0 && inputTokens > 0)
        cachedTokens.toDouble() * 100 / inputTokens else null
}
