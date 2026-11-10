package com.agentlab.bex.layer04_agent_tools.capabilities.calendar.src

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import java.time.OffsetDateTime

/** Calendar 工具只共享本能力的调用上下文，不包含其他业务分支。 */
class CalendarInvocation(call: ToolCall, context: ToolContext, approve: ToolApproval, val api: CalendarActions) : ToolInvocation(call, context, approve) {
    fun timestamp(key: String) = OffsetDateTime.parse(text(key, 64, true)).toInstant().toEpochMilli()
    suspend fun requestPermission(): Boolean = api.hasCalendarPermission() ||
        (approve(context, "calendar_permission", emptyMap(), emptyList()) != null && api.requestCalendarPermission())
}

/** 每个子类仅注册一个提供给模型的操作；统一检查开关、参数和异常。 */
abstract class CalendarTool(private val definition: ToolDefinition, private val api: CalendarActions,
    private val approve: ToolApproval, private val requiresPermission: Boolean = true) : FunctionCallTool {
    final override val approvalHandledInternally = true
    final override val id get() = definition.name
    final override fun timeoutMillis(call: ToolCall) = 300_000L
    final override fun executionDescriptor(call: ToolCall) = ToolExecutionDescriptor(ToolDisplayKind.CALENDAR)
    final override fun discover(settings: AiSettings) = if (settings.calendarEnabled && settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) listOf(definition) else emptyList()
    protected abstract suspend fun perform(input: CalendarInvocation): String
    final override suspend fun execute(call: ToolCall, context: ToolContext): String = try {
        require(context.settings.calendarEnabled && context.settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) { "TOOL_DISABLED" }
        require(call.name == definition.name) { "UNKNOWN_TOOL" }
        currentCoroutineContext().ensureActive()
        context.reportProgress(ToolProgress(ToolProgressStep.VALIDATING))
        val input = CalendarInvocation(call, context, approve, api)
        input.validate(definition)
        if (input.args.has("start")) input.timestamp("start")
        if (input.args.has("end")) input.timestamp("end")
        if (input.args.has("start") && input.args.has("end")) require(input.timestamp("end") > input.timestamp("start")) { "INVALID_TIME_RANGE" }
        if (requiresPermission && !input.requestPermission()) input.declined() else {
            context.reportProgress(ToolProgress(ToolProgressStep.EXECUTING))
            perform(input)
        }
    } catch (e: Throwable) {
        ToolFailure.rethrowFatal(e)
        ExecutionLog.record(context.conversationId, context.turnId, "calendar:" + call.id, "FAILED", e)
        ToolFailure.result(e, context.settings)
    }
}
