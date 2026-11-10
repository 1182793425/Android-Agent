package com.agentlab.bex.layer04_agent_tools

import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.EmptyCoroutineContext

/** 模型可发现的操作描述，parameters 使用 JSON Schema。 */
data class ToolDefinition(val name: String, val description: String, val parameters: String)

/** 本次调用的配置与证据接收入口，执行结果统一由 execute 返回字符串。 */
class ToolContext(
    val settings: AiSettings,
    val conversationId: String? = null,
    val turnId: String? = null,
    onWebEvidence: (WebEvidence) -> Unit = {},
    private val onContextProjection: (ContextProjection) -> Unit = {},
    private val readArchive: (String) -> String? = { null },
    private val onVisionFrame: (VisionFrame) -> Unit = {},
    private val onProgress: (ToolProgress) -> Unit = {},
) {
    private val lock = Any()
    private var released = false
    private val resources = mutableListOf<AutoCloseable>()
    private val evidenceSink = onWebEvidence
    private val resourceCloseFailed = AtomicBoolean(false)
    @Volatile internal var resourceFailure: Throwable? = null
        private set

    /** 附加资源清理失败不能覆盖已执行结果，统一交给注册表合并返回。 */
    internal fun recordCleanupFailure(error: Throwable) {
        if (error is VirtualMachineError || error is ThreadDeath) throw error
        resourceFailure = error
        resourceCloseFailed.set(true)
    }

    fun recordContextProjection(projection: ContextProjection) { synchronized(lock) { if(!released) onContextProjection(projection) } }
    fun archivedResult(reference: String): String? = synchronized(lock) { check(!released) { "CONTEXT_RELEASED" }; readArchive(reference) }
    fun recordVisionFrame(frame: VisionFrame) { synchronized(lock) { if (!released) onVisionFrame(frame) } }

    /** 每个能力在实际阶段切换或取得真实工作量时调用；结束后的迟到进度被丢弃。 */
    fun reportProgress(progress: ToolProgress) {
        require(progress.completed == null || progress.completed >= 0)
        require(progress.total == null || progress.total > 0)
        synchronized(lock) { if (!released) onProgress(progress) }
    }

    /** 仅接收本次调用存活期间的证据，丢弃超时或取消后的迟到结果。 */
    val recordWebEvidence: (WebEvidence) -> Unit = { evidence ->
        synchronized(lock) { if (!released) evidenceSink(evidence) }
    }

    /** 阻塞任务在请求前和分段读取之间检查调用是否已经结束。 */
    fun ensureActive() {
        synchronized(lock) { if (released) throw CancellationException("工具调用已结束") }
    }

    /** 获取资源后立即登记；支持正常结束、异常、超时和取消时统一释放。 */
    fun registerResource(close: () -> Unit): AutoCloseable {
        val closed = AtomicBoolean(false)
        val resource = AutoCloseable {
            if (closed.compareAndSet(false, true)) {
                try { close() } catch (e: Throwable) {
                    if (e is VirtualMachineError || e is ThreadDeath) throw e
                    recordCleanupFailure(e)
                    throw e
                }
            }
        }
        synchronized(lock) {
            if (!released) {
                resources.add(resource)
                return resource
            }
        }
        resource.close()
        throw CancellationException("工具调用已结束")
    }

    /** 阻塞 IO 在后台执行；取消时关闭登记的连接，避免仅取消协程却继续占用网络资源。 */
    suspend fun <T> blockingIo(block: () -> T): T = suspendCancellableCoroutine { continuation ->
        continuation.invokeOnCancellation { releaseResources() }
        Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
            if (continuation.isActive) continuation.resumeWith(runCatching(block))
        })
    }

    /** 逆序清理且单次执行，某个资源关闭失败不影响其他资源；异常由注册表脱敏后返回模型。 */
    internal fun releaseResources(): Boolean {
        val pending = synchronized(lock) {
            released = true
            resources.asReversed().toList().also { resources.clear() }
        }
        var success = true
        pending.forEach { resource ->
            try { resource.close() } catch (e: Throwable) {
                if (e is VirtualMachineError || e is ThreadDeath) throw e
                success = false
            }
        }
        return success && !resourceCloseFailed.get()
    }
}

/** 所有能力共用的注册、发现与调用契约。 */
interface AgentTool {
    /** 写操作必须经统一批准；自行展示具体确认的能力可声明已内部处理。 */
    val approvalRequired: Boolean get() = true
    val approvalHandledInternally: Boolean get() = false
    /** 能力注册标识，须在注册表中唯一。 */
    val id: String

    /** 由三个类型接口固定分类；每个具体能力必须提供不含参数的显示描述。 */
    val type: CapabilityType
    fun executionDescriptor(call: ToolCall): ToolExecutionDescriptor

    /** 展开节点中的操作详情；注册表统一脱敏，不写入高频执行状态。 */
    fun invocationDetails(call: ToolCall): String = ToolInvocationPreview.format(call.arguments)

    /** 根据当前配置发现可用操作；未启用时返回空列表。 */
    fun discover(settings: AiSettings): List<ToolDefinition>

    /** 使用统一调用参数执行操作，返回模型可读取的字符串。 */
    suspend fun execute(call: ToolCall, context: ToolContext): String

    /** 能力可为明确未执行的失败声明一次改用其他策略的机会；注册表统一限制次数。 */
    fun allowsFailureRecovery(call: ToolCall, result: String): Boolean = false

    /** 本轮策略切换后调整可用操作；仅开发者能力可声明，不由远端结果自行决定。 */
    fun operationAvailabilityAfterResult(call: ToolCall, result: String): Map<String, Boolean> = emptyMap()

    /** 明确需要交还用户时，可提供已确定的结束文案；默认仍由模型继续处理。 */
    fun terminalMessage(call: ToolCall, result: String): String? = null

    /** 单次调用的总时限，包含执行等待；具体能力可按校验后的参数覆盖。 */
    fun timeoutMillis(call: ToolCall): Long = 30_000L

    /** 超时回调与释放回调的协作式清理时限，不能在回调中执行不可取消的无限阻塞。 */
    val cleanupTimeoutMillis: Long get() = 5_000L

    /** 仅处理当前调用自身超时；用户取消应继续传播，不转换成工具错误。 */
    suspend fun onTimeout(call: ToolCall, context: ToolContext): String = JSONObject()
        .put("error", "TOOL_TIMEOUT").put("tool", call.name)
        .put("timeout_ms", timeoutMillis(call)).put("failed", true).toString()

    /** 每次真实调用结束后执行，能力可释放本次调用独有的协议会话等附加资源。 */
    suspend fun release(call: ToolCall, context: ToolContext) {}

    /** 默认不缓存，仅同轮可安全复用的只读操作才能返回 true。 */
    fun cacheWithinTurn(operation: String): Boolean = false
}
