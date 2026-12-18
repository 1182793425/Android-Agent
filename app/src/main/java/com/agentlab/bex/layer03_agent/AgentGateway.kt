package com.agentlab.bex.layer03_agent

import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer03_agent.connections.ProviderPresets
import com.agentlab.bex.layer03_agent.prompt.AgentPromptBuilder
import com.agentlab.bex.layer04_agent_tools.*

import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*

/** 所有对话的统一入口；适配器不能修改原始历史或静默删减上下文。 */
class AgentGateway(connections: List<AiConnection>, private val capabilities: List<AgentTool> = emptyList(),
    private val configuredCapabilities: (AiSettings) -> List<AgentTool> = { emptyList() }) {
    private val connections = connections.associateBy { it.protocol }
    val protocols: List<AiProtocol> = this.connections.values.map { AiProtocol(it.protocol, it.displayName) }
    init { require(this.connections.size == connections.size) }
    var protocolFallbackMessage: (UiLanguage) -> String = { ChatFailure.PROTOCOL_OUTPUT.name }
    var authorizeTool: suspend (ToolCall, String?, String?, AiSettings) -> Boolean = { _, _, _, _ -> false }
    val presets get() = ProviderPresets.entries
    suspend fun inspect(profile: ModelProfile, action: InspectionAction, token: String): ProfileInspection =
        connections[profile.protocol]?.inspect(profile, action, token)
            ?: throw AiException(ChatFailure.CONFIGURATION)
    /** 独立无工具审查请求，解析失败与网络失败都回到人工确认。 */
    suspend fun reviewAction(operation: String, fields: Map<String, String>, intent: String, settings: AiSettings): String = try {
        withTimeout(30_000) {
            val reviewerId = settings.approvalReviewerId ?: settings.selectedProfileId
            val reviewer = settings.profiles.firstOrNull { it.id == reviewerId } ?: return@withTimeout "ask"
            if (intent.length > 12_000) return@withTimeout "ask"
            val reviewSettings = settings.selectProfile(settings.profiles, reviewer.id).copy(thinking = ThinkingEffort.OFF)
            val payload = org.json.JSONObject().put("user_request", ToolInvocationPreview.sanitize(intent, settings)).put("operation", operation)
                .put("untrusted_fields", org.json.JSONObject(fields)).toString()
            val reply = connections[reviewer.protocol]?.complete(AiRequest(listOf(
                ChatMessage(role = ChatRole.SYSTEM, text = com.agentlab.bex.layer03_agent.prompt.ApprovalReviewPrompt.SYSTEM),
                ChatMessage(role = ChatRole.USER, text = payload)), reviewSettings, onProgress = {})) ?: return@withTimeout "ask"
            require(reply.toolCalls.isEmpty() && reply.text.length <= 4096)
            val json = org.json.JSONObject(reply.text)
            require(listOf("decision", "risk", "reason").all { json.opt(it) is String })
            require(json.length() == 3 && json.getString("risk") in setOf("low", "medium", "high") && json.getString("reason").length <= 1024)
            val decision = json.getString("decision")
            require(decision in setOf("allow", "ask", "deny"))
            if (decision == "allow" && json.getString("risk") != "low") "ask" else decision
        }
    } catch (e: TimeoutCancellationException) { currentCoroutineContext().ensureActive(); "ask"
    } catch (e: CancellationException) { throw e
    } catch (_: Exception) { "ask" }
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
        var cacheUsage = CacheUsage()
        var visionReviews = emptyList<VisionReview>()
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
        val exchanges = mutableListOf<AiToolExchange>()
        var contextReplacements = 0
        fun publish() {
            onProgress(AgentProgress(pending.copy(visionReviews = visionReviews, cacheUsage = cacheUsage, text = current.text, reasoningText = current.reasoning, contextReplacements = contextReplacements,
                trace = committedTrace.toList() + currentTrace(includePending = true),
                toolExecutions = statuses.values.toList(), toolExchanges = exchanges.map { it.copy(continuation = null) }), phase, statuses.values.toList()))
        }
        val tools = ToolRegistry(capabilities + configuredCapabilities(settings), settings, conversationId, messageId, authorize = { authorizeTool(it, conversationId, messageId, settings) }) { status ->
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
        val evidence = tools.webEvidence
        val seenCalls = mutableSetOf<String>()
        var round = 0
        val consecutiveFailures = mutableMapOf<String, Int>()
        var reportObstacle = false
        var protocolCorrections = 0
        var correctionFrames = emptyList<VisionFrame>()
        var protocolFeedback = emptyList<ChatMessage>()
        // 本轮时间戳只取一次：同一轮内所有请求共用，避免每轮重新取时破坏前缀缓存。
        val turnNote = AgentPromptBuilder.turnNote()
        // 整轮使用同一消息 ID，增量不会被列表当成新消息反复插入。
        while (currentCoroutineContext().isActive) {
            currentCoroutineContext().ensureActive()
            synchronized(progressLock) { currentRound = round; current = AiProgress(""); phase = ConversationPhase.WAITING_MODEL; publish() }
            ExecutionLog.record(conversationId, messageId, "model:$round:${profile.protocol}", "STARTED")
            val stopPrompt = if (reportObstacle) listOf(ChatMessage(role = ChatRole.SYSTEM,
                text = "同一操作连续失败两次。本轮停止行动，仅根据实际结果报告尝试、障碍和必要下一步，不编造成功。")) else emptyList()
            val view = tools.contextView(exchanges.toList())
            synchronized(progressLock) { contextReplacements = view.replacements; publish() }
            val projectionNote = if (view.replacements > 0)
                com.agentlab.bex.layer03_agent.prompt.ContextProjectionPrompt.note() else ""
            val frames = correctionFrames.ifEmpty { tools.takeVisionFrames() }
            correctionFrames = emptyList()
            if (frames.isNotEmpty()) synchronized(progressLock) {
                visionReviews = frames.mapNotNull { frame -> frame.sourceCallId?.let { callId ->
                    val key = "$messageId:r$round:$callId"
                    VisionReviewCache.put(key, frame)
                    VisionReview(callId, key)
                } }
                publish()
            }
            // 设备时间整轮只取一次、投影说明是常量文案，两者都拼在最后一条用户消息末尾。
            // 前缀里任何一个 token 变化都会让整段历史失去服务端缓存，所以不能放进系统提示。
            val requestMessages = if (messages.isEmpty()) messages else messages.toMutableList().also { list ->
                val index = list.indexOfLast { it.role == ChatRole.USER }
                if (index >= 0) {
                    val tail = buildString {
                        append("\n\n").append(turnNote)
                        if (projectionNote.isNotBlank()) append("\n\n").append(projectionNote)
                    }
                    list[index] = list[index].copy(text = list[index].text + tail)
                }
            }
            val result = try {
                val reply = connection.complete(AiRequest(prefix + stopPrompt + protocolFeedback + requestMessages, settings,
                    tools = if (reportObstacle) emptyList() else tools.definitions, exchanges = view.exchanges, frames = frames,
                    onProgress = { progress -> synchronized(progressLock) {
                        current = progress
                        phase = if (progress.parts.lastOrNull()?.kind == TraceKind.THINKING || (progress.reasoning.isNotEmpty() && progress.text.isEmpty()))
                            ConversationPhase.THINKING else if (progress.text.isNotEmpty()) ConversationPhase.RESPONDING else ConversationPhase.WAITING_MODEL
                        publish()
                    } }))
                // 已有结构化调用时剥掉正文里的私有标记；没有调用才是真正的格式错误。
                val text = ProtocolTextGuard.sanitize(reply.text, reply.toolCalls.isNotEmpty())
                if (text != reply.text) ExecutionLog.record(conversationId, messageId, "protocol-text", "STRIPPED_MARKERS")
                val clean = if (text == reply.text) reply else reply.copy(text = text)
                if (frames.isNotEmpty()) synchronized(progressLock) {
                    val actual = buildString {
                        append(clean.text)
                        clean.toolCalls.forEach { append("\n").append(it.name).append(" ").append(it.arguments) }
                    }.take(32_000)
                    visionReviews = visionReviews.map { it.copy(response = ToolInvocationPreview.sanitize(actual, settings, 32_000)) }
                    publish()
                }
                ProtocolTextGuard.validate(clean.text)
                clean
            } catch (e: Exception) {
                    if (frames.isNotEmpty()) synchronized(progressLock) {
                        visionReviews = visionReviews.map { it.copy(failure = (e as? AiException)?.failure?.name ?: e.javaClass.simpleName) }
                        publish()
                    }
                    ExecutionLog.record(conversationId, messageId, "model:$round:${profile.protocol}", if (e is kotlinx.coroutines.CancellationException) "CANCELLED" else "FAILED", e)
                    if (e is AiException && e.failure == ChatFailure.PROTOCOL_OUTPUT) {
                        synchronized(progressLock) { cacheUsage += CacheUsage(missingRequests = 1) }
                        if (protocolCorrections == 0) {
                            protocolCorrections++
                            protocolFeedback = listOf(ChatMessage(role = ChatRole.SYSTEM,
                                text = com.agentlab.bex.layer03_agent.prompt.ProtocolRecoveryPrompt.feedback(e.protocolText, settings)))
                            correctionFrames = frames
                            ExecutionLog.record(conversationId, messageId, "protocol-format-recovery", "STARTED")
                            round++
                            continue
                        }
                        // 修正仍失败时用明确结果收口，不把已执行的工具结果变成一次笼统协议崩溃。
                        val text = protocolFallbackMessage(settings.language)
                        ExecutionLog.record(conversationId, messageId, "protocol-format-recovery", "EXHAUSTED")
                        return@withContext pending.copy(text = text, cacheUsage = cacheUsage, visionReviews = visionReviews,
                            systemPrompt = (prefix + stopPrompt + protocolFeedback).map { it.text },
                            contextReplacements = contextReplacements, webEvidence = evidence.toList(),
                            toolExchanges = exchanges.map { it.copy(continuation = null) },
                            toolExecutions = synchronized(progressLock) { statuses.values.toList() },
                            trace = synchronized(progressLock) { committedTrace.toList() } +
                                ConversationTraceNode("$messageId:format-outcome", TraceKind.TEXT, text, finalAnswer = true),
                            durationMs = (System.nanoTime() - startedAt) / 1_000_000)
                    }
                    if (frames.isNotEmpty() && e is AiException && e.failure == ChatFailure.REQUEST_REJECTED) throw AiException(ChatFailure.IMAGE_INPUT_REJECTED); throw e
                }
            ExecutionLog.record(conversationId, messageId, "model:$round:${profile.protocol}", "COMPLETED")
            synchronized(progressLock) {
                cacheUsage += result.cacheUsage
                // 非流式或未公开推理的响应仍记录实际提供的内容；不伪造内部思考。
                if (current.text != result.text || current.reasoning != result.reasoning.orEmpty())
                    current = AiProgress(result.text, result.reasoning.orEmpty())
            }
            if (result.toolCalls.isEmpty()) return@withContext pending.copy(visionReviews = visionReviews, cacheUsage = cacheUsage, text = result.text, systemPrompt = (prefix + stopPrompt + protocolFeedback).map { it.text }, contextReplacements = contextReplacements,
                provider = result.provider, model = result.model, webEvidence = evidence.toList(),
                toolExchanges = exchanges.map { it.copy(continuation = null) }, reasoningText = result.reasoning,
                toolExecutions = synchronized(progressLock) { statuses.values.toList() }, requestedModel = settings.model,
                trace = synchronized(progressLock) { committedTrace.toList() + currentTrace().map {
                    if (it.kind == TraceKind.TEXT) it.copy(finalAnswer = true) else it
                } }, durationMs = (System.nanoTime() - startedAt) / 1_000_000)
            if (tools.definitions.isEmpty() || reportObstacle) throw AiException(ChatFailure.RESPONSE)
            synchronized(progressLock) { committedTrace.addAll(currentTrace()); current = AiProgress("") }
            val results = result.toolCalls.map { call ->
                if (!seenCalls.add(call.id)) throw AiException(ChatFailure.RESPONSE)
                synchronized(progressLock) {
                    committedTrace.add(ConversationTraceNode("$messageId:tool:${call.id}", TraceKind.TOOL,
                        tools.invocationDetails(call), call.id))
                    phase = ConversationPhase.USING_TOOL
                    publish()
                }
                val item = if (tools.terminalMessage != null) org.json.JSONObject()
                    .put("error", "TURN_ENDED_USER_TAKEOVER").put("failed", true)
                    .put("action_executed", false).toString()
                    else if (reportObstacle) org.json.JSONObject().put("error", "REPEATED_FAILURE_STOP")
                    .put("failed", true).put("reason", "已有操作连续失败两次，剩余动作未执行，请报告障碍").toString()
                    else tools.execute(call)
                val outcome = runCatching { org.json.JSONObject(item) }.getOrNull()
                val failed = outcome?.let { it.optBoolean("failed") || it.has("error") ||
                    (it.has("exit_code") && it.optInt("exit_code") != 0) } == true
                consecutiveFailures[call.name] = if (failed) (consecutiveFailures[call.name] ?: 0) + 1 else 0
                if ((consecutiveFailures[call.name] ?: 0) >= 2 && !tools.allowFailureRecovery(call, item)) reportObstacle = true
                AiToolResult(call.id, item)
            }
            exchanges.add(AiToolExchange(result.toolCalls, results, result.text, result.reasoning, result.continuation))
            tools.terminalMessage?.let { message ->
                return@withContext pending.copy(text = message, cacheUsage = cacheUsage, visionReviews = visionReviews,
                    provider = result.provider, model = result.model, requestedModel = settings.model,
                    systemPrompt = (prefix + stopPrompt + protocolFeedback).map { it.text },
                    contextReplacements = contextReplacements, webEvidence = evidence.toList(),
                    toolExchanges = exchanges.map { it.copy(continuation = null) },
                    toolExecutions = synchronized(progressLock) { statuses.values.toList() },
                    trace = synchronized(progressLock) { committedTrace.toList() } +
                        ConversationTraceNode("$messageId:handover", TraceKind.TEXT, message, finalAnswer = true),
                    durationMs = (System.nanoTime() - startedAt) / 1_000_000)
            }
            round++
        }
        throw CancellationException("对话已停止")
    }
}
