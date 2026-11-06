package com.agentlab.bex.layer04_agent_tools.capabilities.notifications

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*

/** 发送或更新灵动岛实时活动。平台不支持或缺少厂商配置时失败，不冒充普通通知成功。 */
class ShowIsland(private val api: NotificationActions) : FunctionCallTool {
    override val id = "show_island"
    override val approvalRequired = true
    private val definition =
        operationDefinition(
            id,
            "发送或更新灵动岛实时活动。平台不支持或缺少厂商配置时失败，不冒充普通通知成功。",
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
                true,
            )
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
