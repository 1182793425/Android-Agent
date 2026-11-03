package com.agentlab.bex.layer05_common.model

/** 公共数据类型：在 UI、execution、agent 和 storage 之间传递。 */
enum class ChatRole {
    USER,
    AGENT,
}

data class ChatMessage(
    val id: Long,
    val role: ChatRole,
    val text: String,
    val createdAt: Long,
)

enum class ExecutionSource {
    UI,
    WORK_MANAGER,
    NOTIFICATION,
    EXTERNAL,
}

enum class TaskStatus {
    PENDING,
    RUNNING,
    WAITING_FOR_USER,
    SUCCEEDED,
    FAILED,
    CANCELLED,
}

data class ExecutionTask(
    val id: Long,
    val source: ExecutionSource,
    val command: String,
    val status: TaskStatus,
    val createdAt: Long,
    val updatedAt: Long,
    val errorSummary: String?,
)

/** UI observes this snapshot; it doesn't own or advance application state. */
data class ExecutionSnapshot(
    val messages: List<ChatMessage>,
    val latestTask: ExecutionTask?,
)

data class DeviceInfo(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val apiLevel: Int,
)

sealed interface AgentReply {
    data object Demo : AgentReply
    data class DeviceInfoResult(val info: DeviceInfo) : AgentReply
}
