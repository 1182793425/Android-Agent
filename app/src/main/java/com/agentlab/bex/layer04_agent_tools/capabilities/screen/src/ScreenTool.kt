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
    private val definition = operationDefinition(id, description + " 屏幕操作的observation必须逐字使用最近observe_screen、wait_for_screen或set_screen_text结果中screen返回的observation ID，不能填写页面描述。打开应用后先observe_screen；每个动作后旧快照失效：填写成功后使用结果中screen的新ID和节点；没有screen时先observe_screen，不要重复已成功的输入。没有有效快照时不要调用等待或动作。", properties, required)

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
                val result = run(JSONObject(call.arguments), context)
                val output = JSONObject(result)
                if (output.optString("recovery_strategy") == "SCREENSHOT" &&
                    output.has("action_executed") && !output.optBoolean("action_executed")) {
                    val seen = output.optJSONObject("screen")?.optString("observation")
                    if (!seen.isNullOrBlank()) try {
                        context.ensureActive()
                        val frame = access.screenshot(conversation(context), seen)
                        context.ensureActive()
                        context.recordVisionFrame(frame)
                        output.put("recovery_image_attached", true)
                            .put("observation_method", "SCREENSHOT_IMAGE")
                            .put("image_description", frame.description)
                            .put("instruction", "节点动作未执行。已为本轮下一次模型请求附上当前截图；直接理解图片并使用screen中的observation和换算后的屏幕坐标tap_screen，不再重复节点路径。")
                    } catch (e: Throwable) {
                        ToolFailure.rethrowFatal(e)
                        output.put("recovery_image_attached", false)
                            .put("recovery_image_error", ToolFailure.result(e, context.settings))
                            .put("instruction", "节点动作未执行，截图恢复也失败；报告具体障碍，不猜测坐标或自动重试动作。")
                    }
                }
                val finalResult = output.toString()
                if (output.optJSONObject("screen") != null && id !in setOf("observe_screen", "wait_for_screen"))
                    projectScreen(finalResult, context)
                else finalResult
            }
        } catch (e: Throwable) {
            ToolFailure.rethrowFatal(e)
            ToolFailure.result(e, context.settings)
        }

    final override fun allowsFailureRecovery(call: ToolCall, result: String): Boolean {
        if (call.name !in setOf("click_screen_node", "long_click_screen_node", "set_screen_text", "scroll_screen_node")) return false
        val json = runCatching { JSONObject(result) }.getOrNull() ?: return false
        return json.optBoolean("failed") && json.has("action_executed") && !json.optBoolean("action_executed") &&
            json.optString("recovery_strategy") == "SCREENSHOT" && json.optBoolean("recovery_image_attached")
    }

    final override fun operationAvailabilityAfterResult(call: ToolCall, result: String): Map<String, Boolean> {
        val json = runCatching { JSONObject(result) }.getOrNull() ?: return emptyMap()
        val enabled = when {
            allowsFailureRecovery(call, result) -> false
            call.name in setOf("tap_screen", "swipe_screen") && json.optBoolean("accepted") -> true
            else -> return emptyMap()
        }
        return setOf("click_screen_node", "long_click_screen_node", "set_screen_text", "scroll_screen_node")
            .associateWith { enabled }
    }

    final override fun terminalMessage(call: ToolCall, result: String): String? {
        if (call.name !in setOf("wait_for_screen", "request_screen_takeover")) return null
        val json = runCatching { JSONObject(result) }.getOrNull() ?: return null
        return if (json.optString("status") == "WAITING_USER_TAKEOVER")
            json.optString("user_message").takeIf { it.isNotBlank() } else null
    }

    protected fun projectScreen(result: String, context: ToolContext): String {
        val outer = JSONObject(result)
        val screen = outer.optJSONObject("screen") ?: outer
        // 观察前置条件未满足时返回恢复指引，不把无快照结果再次解析成异常。
        if (!screen.has("observation")) return result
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
        for (key in listOf("matched", "verified", "failed", "error", "recovery_strategy", "action_executed", "recommended_strategy")) if (outer.has(key))
            preview.put(key, outer.get(key))
        if (outer.has("recovery_strategy")) preview.put("recovery_instruction", outer.optString("instruction"))
        context.recordContextProjection(ContextProjection(ref, "device-screen", preview.toString()))
        return result
    }

    protected abstract suspend fun run(args: JSONObject, context: ToolContext): String

    protected fun conversation(context: ToolContext) =
        requireNotNull(context.conversationId) { "CONVERSATION_REQUIRED" }
}
