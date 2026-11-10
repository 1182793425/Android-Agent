package com.agentlab.bex.layer04_agent_tools.capabilities.memory

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 保存用户明确要求记住的事实，不保存密码或令牌。 */
class SaveMemory(private val records: RecordRepository) : FunctionCallTool {
    override val id = "save_memory"
    override val approvalRequired = true
    private val definition =
        operationDefinition(
            id,
            "保存用户明确要求记住的事实，不保存密码或令牌。",
            """{"text":{"type":"string","minLength":1,"maxLength":8000}}""",
            listOf("text"),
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
            val id = java.util.UUID.randomUUID().toString()
            records.put("memory", id, input.text("text", 8000, true))
            JSONObject().put("id", id).put("saved", true).toString()
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }
}
