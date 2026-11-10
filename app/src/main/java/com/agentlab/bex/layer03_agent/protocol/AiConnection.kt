package com.agentlab.bex.layer03_agent.protocol

import com.agentlab.bex.layer06_common.model.*

/** BEX protocol v2: normalized messages and transient, paired tool exchanges. */
typealias AiToolDefinition = com.agentlab.bex.layer04_agent_tools.ToolDefinition
typealias AiToolCall = ToolCall
typealias AiToolResult = ToolResult
typealias AiToolExchange = ToolExchange
data class AiRequest(val messages: List<ChatMessage>, val settings: AiSettings,
    val tools: List<AiToolDefinition> = emptyList(), val exchanges: List<AiToolExchange> = emptyList(),
    val frames: List<VisionFrame> = emptyList(),
    /** 当前请求的累计文本快照；回调可能运行在 IO 线程，不能直接修改 UI 状态。 */
    val onProgress: ((AiProgress) -> Unit)? = null)

data class AiProgress(val text: String, val reasoning: String = "", val parts: List<OutputPart> = emptyList(), val connected: Boolean = false)
data class AgentProgress(val message: ChatMessage, val phase: ConversationPhase,
    val tools: List<ToolExecutionStatus> = emptyList())
data class AiReply(val text: String, val provider: String, val model: String,
    val toolCalls: List<AiToolCall> = emptyList(), val reasoning: String? = null,
    val continuation: String? = null, val cacheUsage: CacheUsage = CacheUsage(missingRequests = 1))
interface AiConnection {
    /** 适配器按协议注册，厂商品牌仅是用户连接配置。 */
    val protocol: ConversationProtocol
    val displayName: String get() = protocol.name
    val supportsToolCalls: Boolean get() = false
    suspend fun complete(request: AiRequest): AiReply
    suspend fun inspect(profile: ModelProfile, action: InspectionAction, token: String): ProfileInspection
}
class AiException(val failure: ChatFailure, val httpStatus: Int? = null, val protocolText: String? = null) : Exception(failure.name), DiagnosticFailure {
    override val diagnosticCode: String get() = failure.name +
        (httpStatus?.takeIf { it in 100..599 }?.let { ":HTTP_$it" } ?: "")
}
