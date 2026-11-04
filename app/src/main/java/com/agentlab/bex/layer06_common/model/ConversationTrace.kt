package com.agentlab.bex.layer06_common.model

/** 只记录已呈现的输出与脱敏操作详情；不包含协议续接对象或认证头。 */
enum class TraceKind { THINKING, TEXT, TOOL }
data class OutputPart(val kind: TraceKind, val text: String)
data class ConversationTraceNode(val id: String, val kind: TraceKind, val text: String = "",
    val callId: String? = null, val finalAnswer: Boolean = false)
