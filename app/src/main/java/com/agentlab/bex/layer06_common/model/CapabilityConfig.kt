package com.agentlab.bex.layer06_common.model

import java.util.UUID

/** 能力分类；函数调用由开发者实现，用户只管理其启停。 */
enum class CapabilityType { FUNCTION_CALL, MCP, SKILL }

/** 网页能力独立保存服务凭据，不再依赖聊天模型连接。 */
data class WebSearchSource(
    val id: String = UUID.randomUUID().toString(), val name: String = "DeepSeek",
    val baseUrl: String = "https://api.deepseek.com", val apiKey: String = "",
    val timeoutMs: Long = 60_000, val tested: Boolean = false,
    val protocolId: String = "deepseek_search",
)
data class WebSearchConfig(val providerId: String = "deepseek", val apiKey: String = "", val timeoutMs: Long = 60_000,
    val sources: List<WebSearchSource> = emptyList(), val selectedId: String? = null) {
    val selected: WebSearchSource? get() = sources.firstOrNull { it.id == selectedId }
}
data class WebSearchInspection(val token: String = "", val busy: Boolean = false,
    val success: Boolean = false, val failure: ChatFailure? = null)

data class CapabilityOperation(val name: String, val description: String, val inputSchema: String)

/** 用户配置 MCP 与文本技能；函数调用枚举保留用于读取旧配置，但不允许创建或执行旧 HTTP 配置。 */
data class CapabilityConfig(
    val id: String = UUID.randomUUID().toString(),
    val type: CapabilityType = CapabilityType.SKILL,
    val name: String = "",
    val enabled: Boolean = false,
    val operation: String = "",
    val description: String = "",
    val inputSchema: String = """{"type":"object","properties":{},"additionalProperties":false}""",
    val endpoint: String = "",
    val method: String = "POST",
    val headers: String = "{}",
    val skillContent: String = "",
    val timeoutMs: Long = 30_000,
    val operations: List<CapabilityOperation> = emptyList(),
)

data class CapabilityInspection(
    val token: String = "", val busy: Boolean = false,
    val operations: List<CapabilityOperation> = emptyList(), val failure: ChatFailure? = null,
    val success: Boolean = false,
)

fun AiSettings.capabilityEnabled(type: CapabilityType): Boolean = type in enabledCapabilityTypes

/** 单项保存的稳定标识，不使用全局保存标记表示某个开关的忙碌状态。 */
object CapabilitySettingKey {
    const val WEB_SEARCH = "builtin:websearch"
    const val SEARCH_APPS = "builtin:search_apps"
    const val OPEN_APP = "builtin:open_app"
    const val ALARM = "builtin:alarm"
    const val CALENDAR = "builtin:calendar"
    const val COMMAND_LINE = "builtin:commandline"
    const val CREATE_SKILL = "builtin:create_skill"
    const val DELETE_SKILL = "builtin:delete_skill"
    fun type(type: CapabilityType) = "type:${type.name}"
    fun custom(id: String) = "custom:$id"
}
