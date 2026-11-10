package com.agentlab.bex.layer04_agent_tools

import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import org.json.JSONObject

/** 每轮独立注册与发现能力，统一分发调用；Loop 无需识别具体能力类型。 */
class ToolRegistry(capabilities: List<AgentTool>, private val settings: AiSettings,
    private val conversationId: String? = null,
    private val turnId: String? = null,
    private val authorize: suspend (ToolCall) -> Boolean = { false },
    private val onStatus: (ToolExecutionStatus) -> Unit = {}) {
    private val projections = linkedMapOf<String, ContextProjection>()
    private val archive = mutableMapOf<String, String>()
    data class RequestView(val exchanges: List<ToolExchange>, val replacements: Int)
    fun contextView(exchanges: List<ToolExchange>): RequestView {
        val latest = projections.entries.associate { it.value.group to it.key }
        var count = 0
        val view = exchanges.map { exchange -> exchange.copy(results = exchange.results.map { result ->
            val projection = projections[result.callId]
            if(projection != null && latest[projection.group] != result.callId) { count++; result.copy(content = projection.preview) } else result
        }) }
        return RequestView(view, count)
    }
    private val invocations = mutableMapOf<String, Int>()
    private val operations = linkedMapOf<String, AgentTool>()
    var terminalMessage: String? = null
        private set
    private val unavailableOperations = mutableSetOf<String>()
    private val discoveredDefinitions: List<ToolDefinition>
    val definitions: List<ToolDefinition> get() = discoveredDefinitions.filter { it.name !in unavailableOperations }
    private val vision = mutableListOf<VisionFrame>()
    private var newVision = false
    fun takeVisionFrames(): List<VisionFrame> = if(newVision) vision.toList().also { newVision = false } else emptyList()
    val webEvidence = mutableListOf<WebEvidence>()
    private val completed = mutableMapOf<Pair<String, String>, CachedResult>()

    init {
        require(capabilities.map { it.id }.distinct().size == capabilities.size) { "能力注册标识重复" }
        val discovered = mutableListOf<ToolDefinition>()
        capabilities.forEach { capability ->
            require(capability.id.isNotBlank()) { "能力注册标识不能为空" }
            capability.discover(settings).forEach { definition ->
                require(definition.name.matches(Regex("[a-zA-Z0-9_-]{1,64}"))) { "工具名称格式不合法" }
                require(definition.parameters.length <= 24_000 && JSONObject(definition.parameters).optString("type") == "object") {
                    "工具参数必须使用有界对象 JSON Schema"
                }
                require(operations.put(definition.name, capability) == null) { "工具名称重复" }
                discovered.add(definition)
            }
        }
        discoveredDefinitions = discovered.toList()
    }

    private val grantedRecoveries = mutableSetOf<String>()
    /** 每轮每个操作最多放行一次恢复，未知能力和未明确声明的错误仍按原上限收口。 */
    fun allowFailureRecovery(call: ToolCall, result: String): Boolean {
        if (call.name in grantedRecoveries) return false
        if (operations[call.name]?.allowsFailureRecovery(call, result) != true) return false
        grantedRecoveries.add(call.name)
        return true
    }

    fun invocationDetails(call: ToolCall): String = ToolInvocationPreview.sanitize(
        runCatching { operations[call.name]?.invocationDetails(call) ?: "{}" }.getOrDefault("{}"), settings)

    suspend fun execute(call: ToolCall): String {
        var reporter: ToolExecutionReporter? = null
        return try {
            currentCoroutineContext().ensureActive()
            val capability = operations[call.name]
            val invocation = (invocations[call.name] ?: 0) + 1
            invocations[call.name] = invocation
            val activeReporter = ToolExecutionReporter(call, capability, onStatus, conversationId, turnId, invocation)
            reporter = activeReporter
            executeRegistered(call, capability, activeReporter)
        } catch (e: CancellationException) {
            reporter?.update(ToolExecutionPhase.CANCELLED)
            throw e
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ExecutionLog.record(conversationId, turnId, "tool:${call.id}:${call.name}", "FAILED", e)
            (reporter ?: ToolExecutionReporter(call, null, onStatus, conversationId, turnId))
                .update(ToolExecutionPhase.FAILED, error = "TOOL_EXECUTION_FAILED")
            ToolFailure.result(e, settings)
        }
    }

    private suspend fun executeRegistered(call: ToolCall, capability: AgentTool?, reporter: ToolExecutionReporter): String = coroutineScope {
        reporter.update(ToolExecutionPhase.STARTING)
        if (capability == null || call.arguments.length > 128_000) {
            val code = if (capability == null) "UNKNOWN_TOOL" else "INVALID_ARGUMENTS"
            reporter.update(ToolExecutionPhase.FAILED, error = code)
            return@coroutineScope error(code)
        }
        if (call.name in unavailableOperations) {
            reporter.update(ToolExecutionPhase.FAILED, error = "OPERATION_STRATEGY_CHANGED")
            return@coroutineScope JSONObject().put("error", "OPERATION_STRATEGY_CHANGED")
                .put("failed", true).put("action_executed", false)
                .put("instruction", "本轮恢复策略已切换，此操作不再可用。仅使用当前工具目录；不要重放旧节点或猜测坐标。")
                .toString()
        }
        if (capability.approvalRequired && !capability.approvalHandledInternally && !authorize(call)) {
            reporter.update(ToolExecutionPhase.FAILED, error = "USER_DECLINED")
            return@coroutineScope error("USER_DECLINED")
        }
        val key = call.name to call.arguments
        val allowCache = capability.cacheWithinTurn(call.name)
        if (allowCache) {
            completed[key]?.let { cached ->
                webEvidence.addAll(cached.evidence)
                reporter.update(ToolExecutionPhase.CACHED)
                return@coroutineScope cached.content
            }
        }
        val evidence = mutableListOf<WebEvidence>()
        var frame: VisionFrame? = null
        var projection: ContextProjection? = null
        val context = ToolContext(settings, conversationId = conversationId, turnId = turnId, onWebEvidence = { evidence.add(it) },
            onProgress = { reporter.update(progress = it) }, onVisionFrame = { frame = it.copy(sourceCallId = call.id) }, onContextProjection = { projection = it }, readArchive = { archive[it] })
        val heartbeat = launch { while (isActive) { delay(1_000); reporter.heartbeat() } }
        var cacheable = false
        var cleanupError: String? = null
        var timedOut = false
        var cancelled = false
        var cleanupTimeout = 5_000L
        var cleanupDetail: String? = null
        val result = try {
            val timeout = capability.timeoutMillis(call)
            require(timeout in 1..300_000L) { "工具超时时间必须在 1 到 300000 毫秒之间" }
            cleanupTimeout = capability.cleanupTimeoutMillis
            require(cleanupTimeout in 1..30_000L) { "清理超时时间必须在 1 到 30000 毫秒之间" }
            // 只将本层超时转换为工具结果，调用方取消与其他层抛出的取消异常继续传播。
            reporter.update(ToolExecutionPhase.RUNNING)
            val content = withTimeoutOrNull(timeout) { capability.execute(call, context) }
            if (content != null) {
                cacheable = true
                content
            } else {
                timedOut = true
                // 不再接收执行结果并关闭登记资源；后台阻塞 IO 的迟到结果会被上下文丢弃。
                if (!context.releaseResources()) cleanupError = "TOOL_RELEASE_FAILED"
                withContext(NonCancellable + Dispatchers.IO) {
                    try {
                        withTimeoutOrNull(cleanupTimeout) { capability.onTimeout(call, context) }
                            ?: error("TOOL_TIMEOUT")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Throwable) {
                        ToolFailure.rethrowFatal(e)
                        ExecutionLog.record(conversationId, turnId, "timeout:${call.id}", "FAILED", e)
                        ToolFailure.result(e, settings, "TOOL_TIMEOUT")
                    }
                }
            }
        } catch (e: CancellationException) {
            cancelled = true
            throw e
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ExecutionLog.record(conversationId, turnId, "tool:${call.id}:${call.name}", "FAILED", e)
            ToolFailure.result(e, settings)
        } finally {
            reporter.update(ToolExecutionPhase.RELEASING, ToolProgress(ToolProgressStep.FINISHING))
            // 用户取消也必须完成清理；关闭登记资源与能力自定义清理分别执行。
            withContext(NonCancellable + Dispatchers.IO) {
                if (!context.releaseResources()) cleanupError = "TOOL_RELEASE_FAILED"
                try {
                    val released = withTimeoutOrNull(cleanupTimeout.coerceIn(1, 30_000)) {
                        capability.release(call, context)
                        true
                    }
                    if (released != true) cleanupError = "TOOL_RELEASE_TIMEOUT"
                } catch (e: Throwable) {
                    if (e is VirtualMachineError || e is ThreadDeath) throw e
                    cleanupDetail = ToolFailure.result(IllegalStateException("工具清理失败", e), settings, "TOOL_RELEASE_FAILED")
                    ExecutionLog.record(conversationId, turnId, "release:${call.id}", "FAILED", e)
                    cleanupError = "TOOL_RELEASE_FAILED"
                }
            }
            heartbeat.cancel()
            if (cancelled) reporter.update(ToolExecutionPhase.CANCELLED)
        }
        if (!currentCoroutineContext().isActive) {
            reporter.update(ToolExecutionPhase.CANCELLED)
            currentCoroutineContext().ensureActive()
        }
        context.resourceFailure?.let {
            ExecutionLog.record(conversationId, turnId, "resource-release:${call.id}", "FAILED", it)
            cleanupDetail = ToolFailure.result(IllegalStateException("工具资源关闭失败", it), settings, "TOOL_RELEASE_FAILED")
        }
        webEvidence.addAll(evidence)
        val json = runCatching { JSONObject(result) }.getOrNull()
        val failed = json?.optBoolean("failed") == true || json?.optBoolean("isError") == true ||
            json?.let { it.has("error") && !it.isNull("error") } == true || evidence.any { it.failed }
        val timeout = timedOut || json?.optBoolean("timed_out") == true
        val knownError = json?.optString("error")?.takeIf { it in setOf("PERMISSION_DENIED", "NETWORK_TIMEOUT", "NETWORK_UNAVAILABLE", "USER_DECLINED", "TOOL_DISABLED") }
        val code = cleanupError ?: if (timeout) "TOOL_TIMEOUT" else if(json?.optBoolean("operation_may_have_executed") == true) "OPERATION_UNCERTAIN" else if (failed) knownError ?: "TOOL_EXECUTION_FAILED" else null
        reporter.update(when { cleanupError != null -> ToolExecutionPhase.FAILED; timeout -> ToolExecutionPhase.TIMED_OUT
            failed -> ToolExecutionPhase.FAILED; else -> ToolExecutionPhase.SUCCEEDED }, error = code)
        if (cleanupError != null) return@coroutineScope JSONObject().put("error", cleanupError)
            .put("execution_result", result).put("cleanup_details", cleanupDetail ?: cleanupError).put("failed", true).toString()
        if (!timeout) capability.operationAvailabilityAfterResult(call, result).forEach { (operation, enabled) ->
            if (operation in operations) {
                if (enabled) unavailableOperations.remove(operation) else unavailableOperations.add(operation)
            }
        }
        if (!failed && !timeout) capability.terminalMessage(call, result)?.takeIf { it.isNotBlank() }?.let {
            terminalMessage = ToolInvocationPreview.sanitize(it, settings)
        }
        if(!timeout) projection?.let { projections[call.id] = it; archive.putIfAbsent(it.reference, result) }
        val recoveryImage = failed && json?.optBoolean("recovery_image_attached") == true &&
            capability.allowsFailureRecovery(call, result)
        if ((!failed || recoveryImage) && !timeout) frame?.let { if(vision.size == 2) vision.removeAt(0); vision.add(it); newVision = true }
        if (cacheable && !failed && !timeout && allowCache) completed[key] = CachedResult(result, evidence.toList())
        result
    }

    fun error(code: String): String = JSONObject().put("error", code).put("failed", true).put("verified", false).toString()

    /** 字符串结果与证据一起缓存，避免重复调用丢失来源。 */
    private data class CachedResult(val content: String, val evidence: List<WebEvidence>)
}
