package com.agentlab.bex.layer04_agent.protocol

import com.agentlab.bex.layer05_common.model.*

/** BEX protocol v2: normalized messages and transient, paired tool exchanges. */
data class AiToolDefinition(val name: String, val description: String, val parameters: String)
typealias AiToolCall = ToolCall
typealias AiToolResult = ToolResult
typealias AiToolExchange = ToolExchange
data class AiRequest(val messages: List<ChatMessage>, val settings: AiSettings,
    val tools: List<AiToolDefinition> = emptyList(), val exchanges: List<AiToolExchange> = emptyList(),
    val finishWithoutTools: Boolean = false)
data class AiReply(val text: String, val provider: String, val model: String,
    val toolCalls: List<AiToolCall> = emptyList(), val reasoning: String? = null)
interface AiConnection {
    val providerId: String
    val displayName: String get() = providerId
    val supportsToolCalls: Boolean get() = false
    suspend fun complete(request: AiRequest): AiReply
}
class AiException(val failure: ChatFailure) : Exception(failure.name)
