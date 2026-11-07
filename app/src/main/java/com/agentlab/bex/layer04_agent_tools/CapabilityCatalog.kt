package com.agentlab.bex.layer04_agent_tools

import com.agentlab.bex.layer04_agent_tools.capabilities.websearch.WebSearch
import com.agentlab.bex.layer04_agent_tools.capabilities.mcpservice.McpService
import com.agentlab.bex.layer04_agent_tools.capabilities.skill.Skill
import com.agentlab.bex.layer04_agent_tools.capabilities.mcpservice.src.McpHttpClient
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer06_common.network.HttpTransport
import kotlinx.coroutines.*
import org.json.JSONObject

/** 配置定义在工具层转换为真实能力对象；Loop 只接收统一接口。 */
object CapabilityCatalog {
    fun create(settings: AiSettings): List<AgentTool> = listOf(WebSearch(timeoutMs = settings.webSearch.selected?.timeoutMs ?: 60_000)) + settings.capabilities.filter {
        it.enabled && it.type != CapabilityType.FUNCTION_CALL && settings.capabilityEnabled(it.type)
    }.mapNotNull { config -> when (config.type) {
        CapabilityType.FUNCTION_CALL -> null
        CapabilityType.MCP -> McpService(config)
        CapabilityType.SKILL -> Skill(config)
    } }

    /** 用户主动测试搜索来源，不记录到聊天证据，也不依赖能力启停。 */
    suspend fun inspectWebSource(source: WebSearchSource, settings: AiSettings) {
        require(source.timeoutMs in 100..60_000 && source.name.isNotBlank() && source.name.length <= 128)
        val provider = com.agentlab.bex.layer04_agent_tools.capabilities.websearch.src.DeepSeekWebSearchProvider()
        require(provider.supports(source))
        val context = ToolContext(settings)
        try {
            val evidence = withTimeout(source.timeoutMs) { provider.search(source, "DeepSeek", 1, context) }
            require(evidence.sources.isNotEmpty())
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { check(context.releaseResources()) }
        }
    }

    fun valid(config: CapabilityConfig): Boolean = runCatching {
        require(config.id.matches(Regex("[a-zA-Z0-9-]{1,64}")))
        require(config.name.isNotBlank() && config.name.length <= 128)
        require(config.timeoutMs in 100..300_000L && config.description.length <= 4000)
        when (config.type) {
            CapabilityType.SKILL -> {
                require(config.skillContent.isNotBlank() && config.skillContent.length <= 60_000)
                require(config.operation.matches(Regex("[a-zA-Z0-9_-]{1,64}")))
            }
            CapabilityType.FUNCTION_CALL -> {
                // 函数调用只能由开发者实现并注册，旧版用户 HTTP 配置不再执行。
                return false
            }
            CapabilityType.MCP -> {
                require(HttpTransport.validEndpoint(config.endpoint))
                headers(config)
                require(config.operations.size <= 100)
            }
        }
        true
    }.getOrDefault(false)

    val reservedOperations = setOf("read_archived_tool_result", "extend_screen_scope", "inspect_workspace_image", "use_screen_experience", "get_device_capabilities", "enable_screen_access", "authorize_shizuku", "begin_screen_task", "observe_screen", "capture_screen", "click_screen_node", "long_click_screen_node", "set_screen_text", "scroll_screen_node", "tap_screen", "swipe_screen", "screen_back", "wait_for_screen", "finish_screen_task", "find_screen_experience", "request_screen_takeover", "get_current_location", "copy_workspace_file", "create_workspace_directory", "delete_workspace_file", "list_workspace_files", "move_workspace_file", "read_workspace_text", "write_workspace_text", "list_authorized_documents", "read_authorized_text", "write_authorized_text", "extract_pdf_text", "recognize_image_text", "share_workspace_file", "delete_memory", "save_memory", "search_memory", "cancel_background_task", "create_background_task", "list_background_tasks", "dismiss_captured_notification", "dismiss_own_notification", "enable_notification_listening", "request_notification_permission", "search_notifications", "show_island", "show_notification", "web_search", "web_fetch", "android_shell", "search_apps", "open_app", "create_alarm", "create_calendar_event", "list_calendars", "list_calendar_events", "get_calendar_event", "update_calendar_event", "delete_calendar_event", "get_next_alarm", "show_alarms", "dismiss_alarm", "snooze_alarm", "create_skill", "delete_skill")

    fun validSkill(config: CapabilityConfig): Boolean = config.type == CapabilityType.SKILL && valid(config) &&
        config.operation !in reservedOperations && !config.operation.startsWith("mcp_")

    fun headers(config: CapabilityConfig): Map<String, String> {
        require(config.headers.length <= 16_000)
        val json = JSONObject(config.headers)
        return json.keys().asSequence().associateWith { name ->
            require(name.matches(Regex("[a-zA-Z0-9!#$%&'*+.^_`|~-]+")))
            require(name.lowercase() !in setOf("host", "content-length", "transfer-encoding", "connection", "mcp-session-id", "mcp-protocol-version"))
            val value = json.get(name) as? String ?: throw IllegalArgumentException("请求头必须为字符串")
            require(value.none { it.isISOControl() })
            value
        }
    }

    fun operationName(config: CapabilityConfig, remote: String): String = "mcp_" +
        config.id.replace("-", "").take(16) + "_" + java.security.MessageDigest.getInstance("SHA-256")
            .digest(remote.toByteArray(Charsets.UTF_8)).take(12).joinToString("") { "%02x".format(it) }

    /** 同步只在用户明确操作时发起；目录保存后才向聊天提供可发现操作。 */
    suspend fun inspectMcp(config: CapabilityConfig, settings: AiSettings): List<CapabilityOperation> {
        require(config.type == CapabilityType.MCP && valid(config))
        val context = ToolContext(settings)
        return try {
            withTimeout(config.timeoutMs) { McpHttpClient(config, context).useSession { listTools() } }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { context.releaseResources() }
        }
    }
}
