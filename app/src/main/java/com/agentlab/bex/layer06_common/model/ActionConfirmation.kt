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
) {
    /** 只有单一结论、且不是系统权限流程的请求，才允许记住为该会话的免询问操作。 */
    val grantable: Boolean get() = choices.size <= 1 && operation != "calendar_permission" &&
        !operation.startsWith("mcp_") && !operation.contains("screen") && operation != "authorize_shizuku"
}

/** 界面只回传用户结论；是否记住同类操作由运行时统一落盘。 */
data class ConfirmationResolution(
    val choice: String?,
    val grantForConversation: Boolean = false,
    /** 倒计时结束等非用户操作触发的结论。 */
    val automatic: Boolean = false,
)

fun AiSettings.approvalGranted(chatId: String?, operation: String): Boolean =
    chatId != null && approvalGrants[chatId].orEmpty().any { it == operation }
