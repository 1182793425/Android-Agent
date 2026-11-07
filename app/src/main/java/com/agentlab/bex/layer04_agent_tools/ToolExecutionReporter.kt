package com.agentlab.bex.layer04_agent_tools

import com.agentlab.bex.layer06_common.model.*

/** 单次调用的线程安全状态出口，终态只发布一次，心跳只更新耗时。 */
internal class ToolExecutionReporter(
    call: ToolCall, capability: AgentTool?, private val sink: (ToolExecutionStatus) -> Unit,
    private val conversationId: String? = null, private val turnId: String? = null, invocation: Int = 1,
) {
    private val started = System.nanoTime()
    private var status = ToolExecutionStatus(call.id, capability?.id.orEmpty(), call.name,
        capability?.type ?: CapabilityType.FUNCTION_CALL,
        (capability?.executionDescriptor(call) ?: ToolExecutionDescriptor(ToolDisplayKind.OTHER, call.name)).let {
            it.copy(name = it.name.take(180).map { char -> if (char.isISOControl()) ' ' else char }.joinToString(""))
        }, invocation = invocation)
    private var ended = false
    private var lastEmit = 0L

    @Synchronized fun update(phase: ToolExecutionPhase? = null, progress: ToolProgress? = null, error: String? = null) {
        if (ended) return
        if (phase == null && progress == status.progress) return
        val now = System.nanoTime()
        val next = status.copy(phase = phase ?: status.phase, progress = progress ?: status.progress,
            elapsedMs = (now - started) / 1_000_000, errorCode = error)
        val terminal = !next.active
        // 同阶段高频进度最多每 100 毫秒发布一次；阶段变化和终态立即发布。
        val sameStep = next.progress.step == status.progress.step
        status = next
        if (!terminal && phase == null && sameStep && now - lastEmit < 100_000_000) return
        ended = terminal
        lastEmit = now
        emit(next)
    }

    private fun emit(value: ToolExecutionStatus) {
        try { sink(value) } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ExecutionLog.record(conversationId, turnId, "tool-status:${value.callId}", "FAILED", e)
        }
    }

    @Synchronized fun heartbeat() {
        if (!ended) {
            status = status.copy(elapsedMs = (System.nanoTime() - started) / 1_000_000)
            emit(status)
        }
    }
}
