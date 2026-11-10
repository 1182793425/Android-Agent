package com.agentlab.bex.layer04_agent_tools.capabilities.notifications

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*

/** 移除本会话发出的通知或实时活动。 */
class DismissOwnNotification(private val api: NotificationActions) : FunctionCallTool {
    override val id = "dismiss_own_notification"
    override val approvalRequired = true
    private val definition =
        operationDefinition(
            id,
            "移除本会话发出的通知或实时活动。",
            """{"key":{"type":"string","maxLength":80}}""",
            listOf("key"),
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
            api.dismiss(conversation, input.text("key", 80, true))
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
