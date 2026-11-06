package com.agentlab.bex.layer04_agent_tools.capabilities.notifications

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*

/** 按查询得到的key请求移除一条当前通知，不删除原应用消息。 */
class DismissCapturedNotification(private val api: NotificationActions) : FunctionCallTool {
    override val id = "dismiss_captured_notification"
    override val approvalRequired = true
    private val definition =
        operationDefinition(
            id,
            "按查询得到的key请求移除一条当前通知，不删除原应用消息。",
            """{"key":{"type":"string","maxLength":1000}}""",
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
            api.dismissCaptured(input.text("key", 1000, true))
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
