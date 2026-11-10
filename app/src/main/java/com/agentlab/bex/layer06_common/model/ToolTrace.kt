package com.agentlab.bex.layer06_common.model

/** Normalized tool history. No server session object or opaque provider response is stored. */
data class ToolCall(val id: String, val name: String, val arguments: String)
data class ToolResult(val callId: String, val content: String)
data class ToolExchange(val calls: List<ToolCall>, val results: List<ToolResult>,
    val assistantText: String, val reasoning: String?,
    /** 仅当前执行轮使用的协议续接数据，数据库序列化和最终消息均不保存。 */
    val continuation: String? = null)
