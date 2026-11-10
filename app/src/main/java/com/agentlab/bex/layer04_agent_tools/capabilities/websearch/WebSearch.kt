package com.agentlab.bex.layer04_agent_tools.capabilities.websearch

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer04_agent_tools.capabilities.websearch.src.*
import com.agentlab.bex.layer03_agent.protocol.AiException
import com.agentlab.bex.layer06_common.model.*

/** 网页搜索能力入口，实现函数调用接口；搜索与正文读取作为两个操作统一发现。 */
class WebSearch(
    private val searchProviders: List<WebSearchProvider> = listOf(DeepSeekWebSearchProvider()),
    private val timeoutMs: Long = 60_000L,
) : FunctionCallTool {
    override val approvalRequired = false
    private val adapters = searchProviders.associateBy { it.protocolId }.also { require(it.size == searchProviders.size) }
    override val id = "websearch"
    override fun executionDescriptor(call: ToolCall) = ToolExecutionDescriptor(
        if (call.name == "web_search") ToolDisplayKind.WEB_SEARCH else ToolDisplayKind.WEB_READ)

    /** 网页调用总时限独立于连接与读取的单次 IO 超时。 */
    override fun timeoutMillis(call: ToolCall): Long = timeoutMs

    override fun discover(settings: AiSettings): List<ToolDefinition> =
        if (settings.webSearchAndReadEnabled && settings.webSearch.selected?.tested == true && settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) functions(settings).definitions else emptyList()

    override fun cacheWithinTurn(operation: String): Boolean = operation in setOf("web_search", "web_fetch")

    override suspend fun execute(call: ToolCall, context: ToolContext): String {
        context.reportProgress(ToolProgress(ToolProgressStep.VALIDATING))
        if (!context.settings.webSearchAndReadEnabled || !context.settings.capabilityEnabled(CapabilityType.FUNCTION_CALL)) {
            return org.json.JSONObject().put("error", "TOOL_DISABLED").put("verified", false).toString()
        }
        val evidence = functions(context.settings).execute(call, context)
        context.recordWebEvidence(evidence)
        return evidence.result
    }

    /** 厂商配置选择在能力内部完成，Agent Loop 只依赖统一接口。 */
    private fun functions(settings: AiSettings): WebSearchFunctions {
        val source = settings.webSearch.selected ?: throw AiException(ChatFailure.WEB_UNAVAILABLE)
        if (!source.tested) throw AiException(ChatFailure.WEB_UNAVAILABLE)
        val provider = adapters[source.protocolId]?.takeIf { it.supports(source) }
            ?: throw AiException(ChatFailure.WEB_UNAVAILABLE)
        return WebSearchFunctions(provider, source)
    }
}
