package com.agentlab.bex.layer04_agent_tools.capabilities.applaunch

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 打开应用的独立模型工具，不把启动请求当作应用内任务已完成。 */
class OpenApp(private val api: AppLaunchActions) : FunctionCallTool {
    override val id = "open_app"
    private val definition = operationDefinition(id,
        "用户要求打开应用时，以search_apps返回或用户明确提供的准确包名打开桌面入口。不得猜测包名。仅发送启动请求，不能证明目标界面已显示或应用内任务已完成；不自动重试。BEX须处于前台，或当前轮次持有已授权屏幕任务且已连接无障碍服务。",
        """{"package_name":{"type":"string","minLength":1,"maxLength":255}}""", listOf("package_name"))
    override fun executionDescriptor(call: ToolCall) = ToolExecutionDescriptor(ToolDisplayKind.OPEN_APP)
    override fun discover(settings: AiSettings) = if (settings.openAppsEnabled && settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) listOf(definition) else emptyList()
    override suspend fun execute(call: ToolCall, context: ToolContext): String = try {
        require(context.settings.openAppsEnabled && context.settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) { "TOOL_DISABLED" }
        require(call.name == id) { "UNKNOWN_TOOL" }
        context.reportProgress(ToolProgress(ToolProgressStep.VALIDATING))
        val input = ToolInvocation(call, context)
        input.validate(definition)
        val packageName = input.text("package_name", 255, true)
        require(packageName.matches(Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)*"))) { "INVALID_PACKAGE_NAME" }
        context.reportProgress(ToolProgress(ToolProgressStep.EXECUTING))
        api.open(packageName, context.conversationId, context.turnId)
        JSONObject().put("status", "LAUNCH_REQUEST_SENT").put("package_name", packageName).put("verified", false)
            .put("message", "已向系统发送打开应用请求，未验证目标界面或应用内操作。").toString()
    } catch (e: Throwable) {
        ToolFailure.rethrowFatal(e)
        ExecutionLog.record(context.conversationId, context.turnId, "open-app:${call.id}", "FAILED", e)
        ToolFailure.result(e, context.settings)
    }
}
