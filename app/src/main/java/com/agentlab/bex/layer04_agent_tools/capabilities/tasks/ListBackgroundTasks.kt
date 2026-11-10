package com.agentlab.bex.layer04_agent_tools.capabilities.tasks

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*

/** 持久任务的独立list操作，不保证精确定时，不自动重试写操作。 */
class ListBackgroundTasks(private val api: TaskActions) : FunctionCallTool {
    override val id = "list_background_tasks"
    override val approvalRequired = false
    private val definition =
        operationDefinition(id, "持久任务list，只访问当前会话任务；结果可能等待用户确认，不能宣称必定按秒执行。", """{}""", emptyList())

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
            api.list(conversation)
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
