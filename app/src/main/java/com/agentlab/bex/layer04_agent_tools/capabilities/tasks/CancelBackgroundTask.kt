package com.agentlab.bex.layer04_agent_tools.capabilities.tasks

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*

/** 持久任务的独立cancel操作，不保证精确定时，不自动重试写操作。 */
class CancelBackgroundTask(private val api: TaskActions) : FunctionCallTool {
    override val id = "cancel_background_task"
    override val approvalRequired = true
    private val definition =
        operationDefinition(
            id,
            "持久任务cancel，只访问当前会话任务；结果可能等待用户确认，不能宣称必定按秒执行。",
            """{"id":{"type":"string","maxLength":80}}""",
            listOf("id"),
        )

    override fun executionDescriptor(call: ToolCall) =
        ToolExecutionDescriptor(ToolDisplayKind.OTHER, call.name)

    override fun discover(settings: AiSettings) =
        if (settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) listOf(definition)
        else emptyList()

    override suspend fun execute(call: ToolCall, context: ToolContext): String =
        try {
            require(
                call.name == id && context.settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)
            )
            val input = ToolInvocation(call, context)
            input.validate(definition)
            val conversation = requireNotNull(context.conversationId)
            api.cancel(conversation, input.text("id", 80, true))
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
