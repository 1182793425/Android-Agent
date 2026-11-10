package com.agentlab.bex.layer04_agent_tools.capabilities.documents.src

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*

/** 只共享文件参数校验与异常出口，每个动作独立注册。 */
abstract class DocumentTool(
    private val definition: ToolDefinition,
    protected val api: DocumentActions,
    final override val approvalRequired: Boolean,
) : FunctionCallTool {
    final override val id
        get() = definition.name

    override fun executionDescriptor(call: ToolCall) =
        ToolExecutionDescriptor(ToolDisplayKind.OTHER, call.name)

    override fun discover(settings: AiSettings) =
        if (settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) listOf(definition)
        else emptyList()

    protected abstract suspend fun perform(id: String, input: ToolInvocation): String

    final override suspend fun execute(call: ToolCall, context: ToolContext): String =
        try {
            require(
                context.settings.capabilityEnabled(CapabilityType.FUNCTION_CALL) && call.name == id
            )
            val input = ToolInvocation(call, context)
            input.validate(definition)
            context.reportProgress(ToolProgress(ToolProgressStep.EXECUTING))
            perform(requireNotNull(context.conversationId), input)
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
