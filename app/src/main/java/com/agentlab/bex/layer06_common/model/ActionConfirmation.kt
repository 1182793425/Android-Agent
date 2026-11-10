package com.agentlab.bex.layer06_common.model

/** 一次性确认绑定发起会话与轮次；仅保留经过能力校验的展示字段。 */
data class ConfirmationChoice(val id: String, val label: String)
data class ActionConfirmation(
    val id: String,
    val conversationId: String,
    val turnId: String,
    val operation: String,
    val fields: Map<String, String>,
    val choices: List<ConfirmationChoice> = emptyList(),
)
