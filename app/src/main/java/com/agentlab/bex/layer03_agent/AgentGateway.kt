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
    /** 标题是独立的无工具短请求，不进入聊天历史，也不触发 Agent Loop。 */
    suspend fun title(question: String, settings: AiSettings): String {
        val profile = settings.profiles.firstOrNull { it.id == settings.selectedProfileId } ?: throw AiException(ChatFailure.CONFIGURATION)
        val connection = connections[profile.protocol] ?: throw AiException(ChatFailure.CONFIGURATION)
        val result = connection.complete(AiRequest(
            com.agentlab.bex.layer03_agent.prompt.ConversationTitlePrompt.messages(question),
            settings.copy(thinking = ThinkingEffort.OFF), onProgress = {}))
        return result.text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty().trim().trim('"', '“', '”').take(80)
    }
    suspend fun reply(messages: List<ChatMessage>, settings: AiSettings,
        messageId: String = java.util.UUID.randomUUID().toString(),
        conversationId: String? = null,
        onProgress: (AgentProgress) -> Unit = {}): ChatMessage = withContext(Dispatchers.Default) {
        if (settings.apiKey.isBlank() || settings.model.isBlank()) throw AiException(ChatFailure.CONFIGURATION)
        val profile = settings.profiles.firstOrNull { it.id == settings.selectedProfileId } ?: throw AiException(ChatFailure.CONFIGURATION)
        val connection = connections[profile.protocol] ?: throw AiException(ChatFailure.CONFIGURATION)
        val startedAt = System.nanoTime()
        val pending = ChatMessage(id = messageId, role = ChatRole.ASSISTANT, text = "", provider = profile.providerId,
            model = profile.model, requestedModel = settings.model)
        val progressLock = Any()
        var current = AiProgress("")
        var phase = ConversationPhase.WAITING_MODEL
        val statuses = linkedMapOf<String, ToolExecutionStatus>()
        val committedTrace = mutableListOf<ConversationTraceNode>()
        var currentRound = 0
        fun currentTrace(includePending: Boolean = false): List<ConversationTraceNode> {
            val parts = current.parts.ifEmpty { buildList {
                if (current.reasoning.isNotEmpty()) add(OutputPart(TraceKind.THINKING, current.reasoning))
                if (current.text.isNotEmpty()) add(OutputPart(TraceKind.TEXT, current.text))
            } }
            if (includePending && parts.isEmpty() && phase == ConversationPhase.THINKING)
                return listOf(ConversationTraceNode("$messageId:r$currentRound:p0", TraceKind.THINKING))
            return parts.mapIndexed { index, part -> ConversationTraceNode("$messageId:r$currentRound:p$index", part.kind, part.text) }
        }
        fun publish() {
            onProgress(AgentProgress(pending.copy(text = current.text, reasoningText = current.reasoning,
                trace = committedTrace.toList() + currentTrace(includePending = true)), phase, statuses.values.toList()))
        }
        val tools = ToolRegistry(capabilities + configuredCapabilities(settings), settings, conversationId, messageId) { status ->
            synchronized(progressLock) {
                if (statuses[status.callId]?.phase != status.phase) ExecutionLog.record(conversationId, messageId,
                    "tool:" + status.callId + ":" + status.operation, status.phase.name + (status.errorCode?.let { ":$it" } ?: ""))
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
            synchronized(progressLock) { currentRound = round; current = AiProgress(""); phase = ConversationPhase.WAITING_MODEL; publish() }
            ExecutionLog.record(conversationId, messageId, "model:$round:${profile.protocol}", "STARTED")
            val result = try { connection.complete(AiRequest(prefix + messages, settings,
                tools = tools.definitions, exchanges = exchanges.toList(), finishWithoutTools = finish,
                onProgress = { progress -> synchronized(progressLock) {
                    current = progress
                    phase = if (progress.parts.lastOrNull()?.kind == TraceKind.THINKING || (progress.connected && progress.text.isEmpty()))
                        ConversationPhase.THINKING else if (progress.text.isNotEmpty()) ConversationPhase.RESPONDING else ConversationPhase.WAITING_MODEL
                    publish()
                } })) } catch (e: Exception) {
                    ExecutionLog.record(conversationId, messageId, "model:$round:${profile.protocol}", if (e is kotlinx.coroutines.CancellationException) "CANCELLED" else "FAILED", e); throw e
                }
            ExecutionLog.record(conversationId, messageId, "model:$round:${profile.protocol}", "COMPLETED")
            synchronized(progressLock) {
                // 非流式或未公开推理的响应仍记录实际提供的内容；不伪造内部思考。
                if (current.text != result.text || current.reasoning != result.reasoning.orEmpty())
                    current = AiProgress(result.text, result.reasoning.orEmpty())
            }
            if (result.toolCalls.isEmpty()) return@withContext pending.copy(text = result.text, systemPrompt = prefix.map { it.text },
                provider = result.provider, model = result.model, webEvidence = evidence.toList(),
                toolExchanges = exchanges.map { it.copy(continuation = null) }, reasoningText = result.reasoning,
                toolExecutions = synchronized(progressLock) { statuses.values.toList() }, requestedModel = settings.model,
                trace = synchronized(progressLock) { committedTrace.toList() + currentTrace().map {
                    if (it.kind == TraceKind.TEXT) it.copy(finalAnswer = true) else it
                } }, durationMs = (System.nanoTime() - startedAt) / 1_000_000)
            if (tools.definitions.isEmpty() || finish) throw AiException(ChatFailure.RESPONSE)
            synchronized(progressLock) { committedTrace.addAll(currentTrace()); current = AiProgress("") }
            val results = result.toolCalls.map { call ->
                if (!seenCalls.add(call.id)) throw AiException(ChatFailure.RESPONSE)
                synchronized(progressLock) {
                    committedTrace.add(ConversationTraceNode("$messageId:tool:${call.id}", TraceKind.TOOL,
                        tools.invocationDetails(call), call.id))
                    phase = ConversationPhase.USING_TOOL
                    publish()
                }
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
