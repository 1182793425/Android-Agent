package com.agentlab.bex.layer05_common.model

/** Normalized tool history. No server session object or opaque provider response is stored. */
data class ToolCall(val id: String, val name: String, val arguments: String)
data class ToolResult(val callId: String, val content: String)
data class ToolExchange(val calls: List<ToolCall>, val results: List<ToolResult>,
    val assistantText: String, val reasoning: String?)
