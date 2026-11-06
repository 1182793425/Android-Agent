package com.agentlab.bex.layer04_agent_tools.capabilities.content

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*

/** 识别工作区图片中的中英文文字，结果需核对关键数字。 */
class RecognizeImageText(private val api: ImageTextActions) : FunctionCallTool {
    override val id = "recognize_image_text"
    override val approvalRequired = false
    private val definition =
        operationDefinition(
            id,
            "识别工作区图片中的中英文文字，结果需核对关键数字。",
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
            api.ocr(requireNotNull(context.conversationId), input.text("path", 2048, true))
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
