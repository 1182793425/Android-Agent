package com.agentlab.bex.layer04_agent_tools

import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import org.json.JSONObject

/** 每轮独立注册与发现能力，统一分发调用；Loop 无需识别具体能力类型。 */
class ToolRegistry(capabilities: List<AgentTool>, private val settings: AiSettings,
    private val conversationId: String? = null,
    private val turnId: String? = null,
    private val onStatus: (ToolExecutionStatus) -> Unit = {}) {
    private val operations = linkedMapOf<String, AgentTool>()
    val definitions: List<ToolDefinition>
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
        definitions = discovered.toList()
    }

    fun invocationDetails(call: ToolCall): String = ToolInvocationPreview.sanitize(
        runCatching { operations[call.name]?.invocationDetails(call) ?: "{}" }.getOrDefault("{}"), settings)

    suspend fun execute(call: ToolCall): String = coroutineScope {
        val capability = operations[call.name]
        val reporter = ToolExecutionReporter(call, capability, onStatus)
        reporter.update(ToolExecutionPhase.STARTING)
        if (capability == null || call.arguments.length > 12_000) {
            val code = if (capability == null) "UNKNOWN_TOOL" else "INVALID_ARGUMENTS"
            reporter.update(ToolExecutionPhase.FAILED, error = code)
            return@coroutineScope error(code)
        }
        val key = call.name to call.arguments
        if (capability.cacheWithinTurn(call.name)) {
            completed[key]?.let { cached ->
                webEvidence.addAll(cached.evidence)
                reporter.update(ToolExecutionPhase.CACHED)
                return@coroutineScope cached.content
            }
        }
        val evidence = mutableListOf<WebEvidence>()
        val context = ToolContext(settings, conversationId = conversationId, turnId = turnId, onWebEvidence = { evidence.add(it) },
            onProgress = { reporter.update(progress = it) })
        val heartbeat = launch { while (isActive) { delay(1_000); reporter.heartbeat() } }
        var cacheable = false
        var cleanupError: String? = null
        var timedOut = false
        var cancelled = false
        val result = try {
            val timeout = capability.timeoutMillis(call)
            require(timeout in 1..300_000L) { "工具超时时间必须在 1 到 300000 毫秒之间" }
            require(capability.cleanupTimeoutMillis in 1..30_000L) { "清理超时时间必须在 1 到 30000 毫秒之间" }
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
                        withTimeoutOrNull(capability.cleanupTimeoutMillis) { capability.onTimeout(call, context) }
                            ?: error("TOOL_TIMEOUT")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        error("TOOL_TIMEOUT")
                    }
                }
            }
        } catch (e: CancellationException) {
            cancelled = true
            throw e
        } catch (e: Exception) {
            ExecutionLog.record(conversationId, turnId, "tool:${call.id}:${call.name}", "FAILED", e)
            error("TOOL_EXECUTION_FAILED")
        } finally {
            reporter.update(ToolExecutionPhase.RELEASING, ToolProgress(ToolProgressStep.FINISHING))
            // 用户取消也必须完成清理；关闭登记资源与能力自定义清理分别执行。
            withContext(NonCancellable + Dispatchers.IO) {
                if (!context.releaseResources()) cleanupError = "TOOL_RELEASE_FAILED"
                try {
                    val released = withTimeoutOrNull(capability.cleanupTimeoutMillis.coerceIn(1, 30_000)) {
                        capability.release(call, context)
                        true
                    }
                    if (released != true) cleanupError = "TOOL_RELEASE_TIMEOUT"
                } catch (e: Exception) {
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
        webEvidence.addAll(evidence)
        val json = runCatching { JSONObject(result) }.getOrNull()
        val failed = json?.optBoolean("failed") == true || json?.optBoolean("isError") == true ||
            json?.let { it.has("error") && !it.isNull("error") } == true || evidence.any { it.failed }
        val timeout = timedOut || json?.optBoolean("timed_out") == true
        val code = cleanupError ?: if (timeout) "TOOL_TIMEOUT" else if (failed) "TOOL_EXECUTION_FAILED" else null
        reporter.update(when { cleanupError != null -> ToolExecutionPhase.FAILED; timeout -> ToolExecutionPhase.TIMED_OUT
            failed -> ToolExecutionPhase.FAILED; else -> ToolExecutionPhase.SUCCEEDED }, error = code)
        if (cleanupError != null) return@coroutineScope JSONObject().put("error", cleanupError)
            .put("execution_result", result).put("failed", true).toString()
        if (cacheable && !failed && !timeout && capability.cacheWithinTurn(call.name)) completed[key] = CachedResult(result, evidence.toList())
        result
    }

    fun error(code: String): String = JSONObject().put("error", code).put("verified", false).toString()

    /** 字符串结果与证据一起缓存，避免重复调用丢失来源。 */
    private data class CachedResult(val content: String, val evidence: List<WebEvidence>)
}
