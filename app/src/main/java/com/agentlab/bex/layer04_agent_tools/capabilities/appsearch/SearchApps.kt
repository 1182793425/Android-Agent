package com.agentlab.bex.layer04_agent_tools.capabilities.appsearch

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONArray
import org.json.JSONObject

/** 搜索应用的独立模型工具，只读取桌面可见应用名称与包名。 */
class SearchApps(private val api: AppSearchActions) : FunctionCallTool {
    override val approvalRequired = false
    override val id = "search_apps"
    private val definition = operationDefinition(id,
        "按应用名或包名搜索当前用户下可见且可启动的已安装应用，返回准确包名。不是应用商店搜索，不包含全部系统包或其他用户/工作资料。重名时让用户选择，不猜测包名；has_more=true 时使用next_offset继续查询。",
        """{"query":{"type":"string","minLength":1,"maxLength":128},"limit":{"type":"integer","minimum":1,"maximum":50,"default":20},"offset":{"type":"integer","minimum":0,"maximum":10000,"default":0}}""", listOf("query"))
    override fun executionDescriptor(call: ToolCall) = ToolExecutionDescriptor(ToolDisplayKind.SEARCH_APPS)
    override fun discover(settings: AiSettings) = if (settings.searchAppsEnabled && settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) listOf(definition) else emptyList()
    override suspend fun execute(call: ToolCall, context: ToolContext): String = try {
        require(context.settings.searchAppsEnabled && context.settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) { "TOOL_DISABLED" }
        require(call.name == id) { "UNKNOWN_TOOL" }
        context.reportProgress(ToolProgress(ToolProgressStep.VALIDATING))
        val input = ToolInvocation(call, context)
        input.validate(definition)
        val query = input.text("query", 128, true).trim()
        val limit = if (input.args.has("limit")) input.number("limit", 1, 50).toInt() else 20
        val offset = if (input.args.has("offset")) input.number("offset", 0, 10_000).toInt() else 0
        context.reportProgress(ToolProgress(ToolProgressStep.SEARCHING))
        val page = api.search(query, limit, offset)
        JSONObject().put("apps", JSONArray().apply { page.apps.forEach {
            put(JSONObject().put("name", it.name).put("package_name", it.packageName))
        } }).put("matched_count", page.matchedCount).put("has_more", page.nextOffset != null)
            .put("next_offset", page.nextOffset ?: JSONObject.NULL)
            .put("scope", "current_user_visible_launcher_apps").toString()
    } catch (e: Throwable) {
        ToolFailure.rethrowFatal(e)
        ExecutionLog.record(context.conversationId, context.turnId, "search-apps:${call.id}", "FAILED", e)
        ToolFailure.result(e, context.settings)
    }
}
