package com.agentlab.bex.layer04_agent_tools.capabilities.memory

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 按ID删除用户保存的记忆。 */
class DeleteMemory(private val records: RecordRepository) : FunctionCallTool {
    override val id = "delete_memory"
    override val approvalRequired = true
    private val definition =
        operationDefinition(
            id,
            "按ID删除用户保存的记忆。",
            """{"id":{"type":"string","maxLength":80}}""",
            listOf("id"),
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
            records.delete("memory", input.text("id", 80, true))
            JSONObject().put("deleted", true).toString()
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
