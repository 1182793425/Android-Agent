package com.agentlab.bex.layer04_agent_tools.capabilities.content

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*

/** 读取PDF指定页的文本，不渲染图片。必须核对truncated和页码。 */
class ExtractPdfText(private val api: PdfTextActions) : FunctionCallTool {
    override val id = "extract_pdf_text"
    override val approvalRequired = false
    private val definition =
        operationDefinition(
            id,
            "读取PDF指定页的文本，不渲染图片。必须核对truncated和页码。",
            """{"path":{"type":"string","maxLength":2048},"start_page":{"type":"integer","minimum":1},"pages":{"type":"integer","minimum":1,"maximum":10}}""",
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
            api.pdf(
                requireNotNull(context.conversationId),
                input.text("path", 2048, true),
                if (input.args.has("start_page")) input.number("start_page", 1, 100000).toInt()
                else 1,
                if (input.args.has("pages")) input.number("pages", 1, 10).toInt() else 5,
            )
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
