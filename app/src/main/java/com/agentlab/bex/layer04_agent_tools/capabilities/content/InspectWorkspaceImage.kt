package com.agentlab.bex.layer04_agent_tools.capabilities.content

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 图片通过独立临时通道传输，不能把文件路径伪装成模型已看见图片。 */
class InspectWorkspaceImage(private val api: WorkspaceVisionActions) : FunctionCallTool {
    override val id = "inspect_workspace_image"
    private val definition =
        operationDefinition(
            id,
            "将当前会话工作区图片作为视觉输入发给本轮模型；需要模型支持图片，拒绝时明确失败。图片不额外写入聊天数据库。",
            """{"path":{"type":"string","maxLength":4096}}""",
            listOf("path"),
        )

    override fun executionDescriptor(call: ToolCall) =
        ToolExecutionDescriptor(ToolDisplayKind.IMAGE_INSPECTION, id)

    override fun discover(settings: AiSettings) =
        if (settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) listOf(definition)
        else emptyList()

    override suspend fun execute(call: ToolCall, context: ToolContext): String =
        try {
            require(
                call.name == id && context.settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)
            )
            ToolInvocation(call, context).validate(definition)
            context.reportProgress(ToolProgress(ToolProgressStep.READING))
            context.recordVisionFrame(
                api.read(
                    requireNotNull(context.conversationId),
                    JSONObject(call.arguments).getString("path"),
                )
            )
            JSONObject()
                .put("status", "IMAGE_ATTACHED_TO_NEXT_REQUEST")
                .put("verified", false)
                .toString()
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
