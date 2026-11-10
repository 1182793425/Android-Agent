package com.agentlab.bex.layer04_agent_tools.capabilities.notifications

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*

/** 打开通知监听设置，用户开启后才可读取有限通知；会保存有限加密记录，不含完整历史。 */
class EnableNotificationListening(private val api: NotificationActions) : FunctionCallTool {
    override val id = "enable_notification_listening"
    override val approvalRequired = true
    private val definition =
        operationDefinition(id, "打开通知监听设置，用户开启后才可读取有限通知；会保存有限加密记录，不含完整历史。", """{}""", emptyList())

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
            api.openListenerSettings()
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
