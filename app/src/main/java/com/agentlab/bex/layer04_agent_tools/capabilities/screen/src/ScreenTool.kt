package com.agentlab.bex.layer04_agent_tools.capabilities.screen.src

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 共用启停、参数与异常边界，每个操作仍独立定义和注册。 */
abstract class ScreenTool(
    private val access: ScreenActions,
    final override val id: String,
    description: String,
    properties: String = "{}",
    required: List<String> = emptyList(),
    final override val approvalRequired: Boolean = true,
) : FunctionCallTool {
    private val definition = operationDefinition(id, description, properties, required)

    override fun discover(settings: AiSettings) =
        if (settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) listOf(definition)
        else emptyList()

    override fun executionDescriptor(call: ToolCall) =
        ToolExecutionDescriptor(ToolDisplayKind.SCREEN, id)

    override fun timeoutMillis(call: ToolCall) = 180_000L

    final override suspend fun execute(call: ToolCall, context: ToolContext): String =
        try {
            require(
                call.name == id && context.settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)
            )
            ToolInvocation(call, context).validate(definition)
            context.reportProgress(ToolProgress(ToolProgressStep.VALIDATING))
            context.ensureActive()
            if (
                id !in
                    setOf(
                        "get_device_capabilities",
                        "enable_screen_access",
                        "authorize_shizuku",
                        "begin_screen_task",
                        "find_screen_experience",
                    )
            )
                access.assertOwner(conversation(context), requireNotNull(context.turnId))
            context.reportProgress(ToolProgress(ToolProgressStep.EXECUTING))
            kotlinx.coroutines.withContext(
                DeviceCallIdentity(conversation(context), requireNotNull(context.turnId))
            ) {
                run(JSONObject(call.arguments), context)
            }
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }

    protected fun projectScreen(result: String, context: ToolContext): String {
        val outer = JSONObject(result)
        val screen = outer.optJSONObject("screen") ?: outer
        val ref = screen.getString("observation")
        val preview =
            JSONObject()
                .put("reference", ref)
                .put("archived", true)
                .put("not_current_screen", true)
                .put("package", screen.optString("package"))
                .put("version", screen.optString("version"))
                .put("fingerprint", screen.optString("fingerprint"))
                .put("instruction", "过期界面快照已摘要；若需要旧信息可按reference读取原文，操作必须使用最新观察。")
        for (key in listOf("matched", "verified", "failed", "error")) if (outer.has(key))
            preview.put(key, outer.get(key))
        context.recordContextProjection(ContextProjection(ref, "device-screen", preview.toString()))
        return result
    }

    protected abstract suspend fun run(args: JSONObject, context: ToolContext): String

    protected fun conversation(context: ToolContext) =
        requireNotNull(context.conversationId) { "CONVERSATION_REQUIRED" }
}
