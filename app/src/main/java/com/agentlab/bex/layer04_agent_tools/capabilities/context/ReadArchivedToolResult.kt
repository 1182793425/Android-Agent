package com.agentlab.bex.layer04_agent_tools.capabilities.context

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 仅能读取本轮已取得的归档数据，不跨会话，不重新执行原操作。 */
class ReadArchivedToolResult : FunctionCallTool {
    override val id = "read_archived_tool_result"
    override val approvalRequired = false
    private val definition =
        operationDefinition(
            id,
            "按过期工具摘要中的reference读取本轮原始结果，供提取先前信息；旧界面不代表当前状态，不能用旧节点直接操作。",
            """{"reference":{"type":"string","maxLength":80}}""",
            listOf("reference"),
        )

    override fun discover(settings: AiSettings) =
        if (settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) listOf(definition)
        else emptyList()

    override fun executionDescriptor(call: ToolCall) =
        ToolExecutionDescriptor(ToolDisplayKind.CONTEXT_READ, id)

    override suspend fun execute(call: ToolCall, context: ToolContext): String =
        try {
            require(
                call.name == id && context.settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)
            )
            ToolInvocation(call, context).validate(definition)
            val reference = JSONObject(call.arguments).getString("reference")
            val raw =
                checkNotNull(context.archivedResult(reference)) {
                    "CONTEXT_REFERENCE_NOT_FOUND_IN_THIS_TURN"
                }
            context.reportProgress(ToolProgress(ToolProgressStep.READING))
            context.recordContextProjection(
                ContextProjection(
                    reference,
                    "context-recall",
                    JSONObject()
                        .put("reference", reference)
                        .put("archived", true)
                        .put("instruction", "旧数据已摘要，必要时可再次按引用读取；不能作为当前界面操作依据。")
                        .toString(),
                )
            )
            JSONObject()
                .put("archived", true)
                .put("not_current_screen", true)
                .put("reference", reference)
                .put("original_result", runCatching { JSONObject(raw) }.getOrDefault(raw))
                .toString()
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
