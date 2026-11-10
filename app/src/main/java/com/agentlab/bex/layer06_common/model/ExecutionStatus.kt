package com.agentlab.bex.layer06_common.model

/** 工具与界面共用的执行模型，不携带调用参数、密钥或原始工具输出。 */
enum class ToolExecutionPhase { STARTING, RUNNING, RELEASING, SUCCEEDED, FAILED, TIMED_OUT, CANCELLED, CACHED }
enum class ToolProgressStep { VALIDATING, CONNECTING, SEARCHING, READING, EXECUTING, LOADING, SAVING, DELETING, FINISHING }
enum class ToolDisplayKind { CONTEXT_READ, SCREEN, IMAGE_INSPECTION, WEB_SEARCH, WEB_READ, ANDROID_SHELL, SEARCH_APPS, OPEN_APP, ALARM, CALENDAR, CREATE_SKILL, DELETE_SKILL, SKILL, MCP, OTHER }
enum class ToolProgressUnit { UNITS, CHARACTERS, BYTES }

data class ToolExecutionDescriptor(val kind: ToolDisplayKind, val name: String = "")

/** 有真实工作量时提供 completed/total；未知总量时保持空值，不模拟百分比。 */
data class ToolProgress(val step: ToolProgressStep, val completed: Long? = null, val total: Long? = null,
    val unit: ToolProgressUnit = ToolProgressUnit.UNITS) {
    val fraction: Float? get() = if (completed != null && total != null && total > 0)
        (completed.toDouble() / total).coerceIn(0.0, 1.0).toFloat() else null
}

data class ToolExecutionStatus(
    val callId: String,
    val toolId: String,
    val operation: String,
    val type: CapabilityType,
    val display: ToolExecutionDescriptor,
    val phase: ToolExecutionPhase = ToolExecutionPhase.STARTING,
    val progress: ToolProgress = ToolProgress(ToolProgressStep.VALIDATING),
    val elapsedMs: Long = 0,
    val errorCode: String? = null,
    val invocation: Int = 1,
) {
    val active: Boolean get() = when (phase) {
        ToolExecutionPhase.STARTING, ToolExecutionPhase.RUNNING, ToolExecutionPhase.RELEASING -> true
        else -> false
    }
}

enum class ConversationPhase { PREPARING, WAITING_MODEL, THINKING, RESPONDING, USING_TOOL, COMPLETED, FAILED, CANCELLED }
data class ConversationExecutionStatus(
    val conversationId: String,
    val messageId: String,
    val phase: ConversationPhase = ConversationPhase.PREPARING,
    val tools: List<ToolExecutionStatus> = emptyList(),
)

/** 高频执行状态独立发布，避免 token 和心跳驱动设置页、侧边栏与输入区重组。 */
data class ChatLiveSnapshot(val executionStatus: ConversationExecutionStatus? = null, val message: ChatMessage? = null)
