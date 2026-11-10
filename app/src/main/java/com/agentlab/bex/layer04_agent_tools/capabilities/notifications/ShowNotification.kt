package com.agentlab.bex.layer04_agent_tools.capabilities.notifications

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*

/** 发送或更新普通通知，不保证用户已看到。 */
class ShowNotification(private val api: NotificationActions) : FunctionCallTool {
    override val id = "show_notification"
    override val approvalRequired = true
    private val definition =
        operationDefinition(
            id,
            "发送或更新普通通知，不保证用户已看到。",
            """{"key":{"type":"string","maxLength":80},"title":{"type":"string","maxLength":100},"text":{"type":"string","maxLength":2000}}""",
            listOf("key", "title", "text"),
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
            api.show(
                conversation,
                input.text("key", 80, true),
                input.text("title", 100, true),
                input.text("text", 2000),
                false,
            )
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
