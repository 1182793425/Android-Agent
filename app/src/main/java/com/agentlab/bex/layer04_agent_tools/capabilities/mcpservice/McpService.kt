package com.agentlab.bex.layer04_agent_tools.capabilities.mcpservice

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.McpTool
import com.agentlab.bex.layer04_agent_tools.capabilities.mcpservice.src.McpHttpClient
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 远端 MCP 服务入口；使用保存的目录发现能力，真实调用建立独立协议会话。 */
class McpService(private val config: CapabilityConfig) : McpTool {
    override val id = "mcp_${config.id}"
    override fun executionDescriptor(call: ToolCall) = ToolExecutionDescriptor(ToolDisplayKind.MCP,
        config.name + " · " + (config.operations.firstOrNull { CapabilityCatalog.operationName(config, it.name) == call.name }?.name ?: call.name))
    override fun timeoutMillis(call: ToolCall): Long = config.timeoutMs
    override fun discover(settings: AiSettings): List<ToolDefinition> = if (available(settings)) config.operations.map {
        ToolDefinition(CapabilityCatalog.operationName(config, it.name), "${config.name}: ${it.name}. ${it.description}", it.inputSchema)
    } else emptyList()

    override suspend fun execute(call: ToolCall, context: ToolContext): String {
        context.reportProgress(ToolProgress(ToolProgressStep.VALIDATING))
        if (!available(context.settings)) return """{"error":"TOOL_DISABLED","failed":true}"""
        val operation = config.operations.firstOrNull { CapabilityCatalog.operationName(config, it.name) == call.name }
            ?: return """{"error":"UNKNOWN_TOOL","failed":true}"""
        return McpHttpClient(config, context).useSession {
            callTool(operation.name, JSONObject(call.arguments)).toString()
        }
    }

    private fun available(settings: AiSettings) = config.enabled && settings.capabilityEnabled(CapabilityType.MCP) && CapabilityCatalog.valid(config)
}
