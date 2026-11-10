package com.agentlab.bex.layer04_agent_tools.capabilities.websearch.src

import java.net.URI

/** 校验网页搜索和正文读取使用的公开 HTTP/HTTPS 地址格式。 */
fun isValidWebSearchUrl(value: String): Boolean = runCatching {
    val uri = URI(value)
    value.length in 1..8192 && uri.scheme?.lowercase() in listOf("http", "https") &&
        !uri.host.isNullOrBlank() && uri.userInfo == null && value.none { it.isISOControl() }
}.getOrDefault(false)
