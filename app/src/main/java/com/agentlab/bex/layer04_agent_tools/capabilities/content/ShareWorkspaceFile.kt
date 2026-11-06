package com.agentlab.bex.layer04_agent_tools.capabilities.content

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*

/** 打开系统分享面板导出工作区文件，不能宣称已发送给任何人。 */
class ShareWorkspaceFile(private val api: FileExportActions) : FunctionCallTool {
    override val id = "share_workspace_file"
    override val approvalRequired = true
    private val definition =
        operationDefinition(
            id,
            "打开系统分享面板导出工作区文件，不能宣称已发送给任何人。",
            """{"path":{"type":"string","maxLength":2048}}""",
            listOf("path"),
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
            context.reportProgress(ToolProgress(ToolProgressStep.READING))
            api.export(requireNotNull(context.conversationId), input.text("path", 2048, true))
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
