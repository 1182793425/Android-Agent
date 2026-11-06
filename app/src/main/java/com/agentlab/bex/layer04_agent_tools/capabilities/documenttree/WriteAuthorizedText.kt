package com.agentlab.bex.layer04_agent_tools.capabilities.documenttree

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*

/** 已授权目录中独立的write操作。 */
class WriteAuthorizedText(private val api: DocumentTreeActions) : FunctionCallTool {
    override val id = "write_authorized_text"
    override val approvalRequired = true
    private val definition =
        operationDefinition(
            id,
            "在当前会话明确授权的SAF目录中write。只能使用用户授权或目录查询返回的URI，不猜测，不使用Shell路径。",
            """{"uri":{"type":"string","maxLength":8192},"text":{"type":"string","maxLength":100000}}""",
            listOf("uri", "text"),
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
            api.write(
                requireNotNull(context.conversationId),
                input.text("uri", 8192, true),
                input.text("text", 100000),
            )
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
