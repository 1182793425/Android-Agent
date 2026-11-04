package com.agentlab.bex.layer03_agent

import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer03_agent.connections.ProviderPresets
import com.agentlab.bex.layer03_agent.prompt.AgentPromptBuilder
import com.agentlab.bex.layer04_agent_tools.*

import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 所有对话的统一入口；适配器不能修改原始历史或静默删减上下文。 */
class AgentGateway(connections: List<AiConnection>, private val capabilities: List<AgentTool> = emptyList(),
    private val configuredCapabilities: (AiSettings) -> List<AgentTool> = { emptyList() }) {
    private val connections = connections.associateBy { it.protocol }
    val protocols: List<AiProtocol> = this.connections.values.map { AiProtocol(it.protocol, it.displayName) }
    init { require(this.connections.size == connections.size) }
    val presets get() = ProviderPresets.entries
    suspend fun inspect(profile: ModelProfile, action: InspectionAction, token: String): ProfileInspection =
        connections[profile.protocol]?.inspect(profile, action, token)
            ?: throw AiException(ChatFailure.CONFIGURATION)
    suspend fun reply(messages: List<ChatMessage>, settings: AiSettings,
        messageId: String = java.util.UUID.randomUUID().toString(),
        onProgress: (AgentProgress) -> Unit = {}): ChatMessage = withContext(Dispatchers.Default) {
        if (settings.apiKey.isBlank() || settings.model.isBlank()) throw AiException(ChatFailure.CONFIGURATION)
        val profile = settings.profiles.firstOrNull { it.id == settings.selectedProfileId } ?: throw AiException(ChatFailure.CONFIGURATION)
        val connection = connections[profile.protocol] ?: throw AiException(ChatFailure.CONFIGURATION)
        val pending = ChatMessage(id = messageId, role = ChatRole.ASSISTANT, text = "", provider = profile.providerId,
            model = profile.model, requestedModel = settings.model)
        val progressLock = Any()
        var current = AiProgress("")
        var phase = ConversationPhase.WAITING_MODEL
        val statuses = linkedMapOf<String, ToolExecutionStatus>()
        fun publish() {
            onProgress(AgentProgress(pending.copy(text = current.text, reasoningText = current.reasoning), phase, statuses.values.toList()))
        }
        val tools = ToolRegistry(capabilities + configuredCapabilities(settings), settings) { status ->
            synchronized(progressLock) {
                statuses[status.callId] = status
                phase = ConversationPhase.USING_TOOL
                publish()
            }
        }
        if (tools.definitions.isNotEmpty() && !connection.supportsToolCalls) throw AiException(ChatFailure.TOOLS_UNAVAILABLE)
        val prefix = AgentPromptBuilder.prefix(settings)
        val exchanges = mutableListOf<AiToolExchange>()
        val evidence = tools.webEvidence
        val seenCalls = mutableSetOf<String>()
        var calls = 0
        // 整轮使用同一消息 ID，增量不会被列表当成新消息反复插入。
        for (round in 0..6) {
            val finish = round == 6 || calls >= 12
            synchronized(progressLock) { current = AiProgress(""); phase = ConversationPhase.WAITING_MODEL; publish() }
            val result = connection.complete(AiRequest(prefix + messages, settings,
                tools = tools.definitions, exchanges = exchanges.toList(), finishWithoutTools = finish,
                onProgress = { progress -> synchronized(progressLock) {
                    current = progress
                    phase = if (progress.text.isNotEmpty()) ConversationPhase.RESPONDING else ConversationPhase.THINKING
                    publish()
                } }))
            if (result.toolCalls.isEmpty()) return@withContext pending.copy(text = result.text,
                provider = result.provider, model = result.model, webEvidence = evidence.toList(),
                toolExchanges = exchanges.map { it.copy(continuation = null) }, reasoningText = result.reasoning,
                toolExecutions = synchronized(progressLock) { statuses.values.toList() }, requestedModel = settings.model)
            if (tools.definitions.isEmpty() || finish) throw AiException(ChatFailure.RESPONSE)
            val results = result.toolCalls.map { call ->
                if (!seenCalls.add(call.id)) throw AiException(ChatFailure.RESPONSE)
                val item = if (calls >= 12) tools.error("TURN_TOOL_LIMIT") else {
                    calls++
                    tools.execute(call)
                }
                AiToolResult(call.id, item)
            }
            exchanges.add(AiToolExchange(result.toolCalls, results, result.text, result.reasoning, result.continuation))
        }
        throw AiException(ChatFailure.RESPONSE)
    }
}
