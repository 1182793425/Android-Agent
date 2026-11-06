package com.agentlab.bex.layer04_agent_tools.capabilities.notifications

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*

/** 请求系统通知权限，由用户选择，不能自动授予。 */
class RequestNotificationPermission(private val api: NotificationActions) : FunctionCallTool {
    override val id = "request_notification_permission"
    override val approvalRequired = true
    private val definition =
        operationDefinition(id, "请求系统通知权限，由用户选择，不能自动授予。", """{}""", emptyList())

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
            api.requestPermission()
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
