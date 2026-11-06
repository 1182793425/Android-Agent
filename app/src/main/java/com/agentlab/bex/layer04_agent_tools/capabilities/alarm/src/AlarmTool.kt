package com.agentlab.bex.layer04_agent_tools.capabilities.alarm.src

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*

/** Alarm 工具只共享本能力的调用上下文，不包含其他业务分支。 */
class AlarmInvocation(call: ToolCall, context: ToolContext, approve: ToolApproval, val api: AlarmActions) : ToolInvocation(call, context, approve)

/** 每个子类仅注册一个提供给模型的操作；统一检查开关、参数和异常。 */
abstract class AlarmTool(private val definition: ToolDefinition, private val api: AlarmActions,
    private val approve: ToolApproval) : FunctionCallTool {
    final override val approvalHandledInternally = true
    final override val id get() = definition.name
    final override fun timeoutMillis(call: ToolCall) = 300_000L
    final override fun executionDescriptor(call: ToolCall) = ToolExecutionDescriptor(ToolDisplayKind.ALARM)
    final override fun discover(settings: AiSettings) = if (settings.alarmEnabled && settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) listOf(definition) else emptyList()
    protected abstract suspend fun perform(input: AlarmInvocation): String
    final override suspend fun execute(call: ToolCall, context: ToolContext): String = try {
        require(context.settings.alarmEnabled && context.settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) { "TOOL_DISABLED" }
        require(call.name == definition.name) { "UNKNOWN_TOOL" }
        currentCoroutineContext().ensureActive()
        context.reportProgress(ToolProgress(ToolProgressStep.VALIDATING))
        val input = AlarmInvocation(call, context, approve, api)
        input.validate(definition)
        context.reportProgress(ToolProgress(ToolProgressStep.EXECUTING))
        perform(input)
    } catch (e: Throwable) {
        ToolFailure.rethrowFatal(e)
        ExecutionLog.record(context.conversationId, context.turnId, "alarm:" + call.id, "FAILED", e)
        ToolFailure.result(e, context.settings)
    }
}
