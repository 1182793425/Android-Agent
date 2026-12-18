package com.agentlab.bex.layer06_common.model

import java.util.UUID

enum class ChatRole { SYSTEM, USER, ASSISTANT }
enum class MessageDelivery { COMPLETE, STREAMING, INTERRUPTED }
data class ChatMessage(
    val id: String = UUID.randomUUID().toString(),
    val role: ChatRole,
    val text: String,
    val provider: String? = null,
    val model: String? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val webEvidence: List<WebEvidence> = emptyList(),
    val toolExchanges: List<ToolExchange> = emptyList(),
    val reasoningText: String? = null,
    val requestedModel: String? = null,
    val toolExecutions: List<ToolExecutionStatus> = emptyList(),
    val trace: List<ConversationTraceNode> = emptyList(),
    val durationMs: Long? = null,
    val systemPrompt: List<String> = emptyList(),
    val delivery: MessageDelivery = MessageDelivery.COMPLETE,
    val contextReplacements: Int = 0,
    val cacheUsage: CacheUsage = CacheUsage(),
    val visionReviews: List<VisionReview> = emptyList(),
    /** 本轮经过的批准环节，用于对话详情复核；不进入模型请求。 */
    val approvals: List<ApprovalRecord> = emptyList(),
)
data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val messages: List<ChatMessage> = emptyList(),
    val selection: ConversationSelection? = null,
    val title: String = "",
)

data class ConversationSelection(val connectionId: String?, val modelId: String, val thinking: ThinkingEffort)
enum class UiLanguage(val tag: String) { CN("zh-CN"), EN("en") }
enum class UiThemeMode { SYSTEM, LIGHT, DARK }

enum class ThinkingEffort { OFF, ON, MINIMAL, LOW, MEDIUM, HIGH, XHIGH, MAX }

data class AiProtocol(val id: ConversationProtocol, val name: String)

enum class ApprovalMode { ASK, REVIEW, ALLOW }

data class AiSettings(
    val provider: String = "deepseek",
    val model: String = "deepseek-flash",
    val apiKey: String = "",
    val configuredModels: List<String> = listOf(model),
    val thinking: ThinkingEffort = ThinkingEffort.OFF,
    val language: UiLanguage = UiLanguage.CN,
    val themeMode: UiThemeMode = UiThemeMode.SYSTEM,
    val profiles: List<ModelProfile> = emptyList(),
    val selectedProfileId: String? = null,
    val appearance: Map<String, Float> = emptyMap(),
    val catalogs: List<ModelCatalog> = emptyList(),
    val webSearchAndReadEnabled: Boolean = false,
    val webSearch: WebSearchConfig = WebSearchConfig(),
    val commandLineEnabled: Boolean = true,
    val approvalMode: ApprovalMode = ApprovalMode.ASK,
    val approvalModes: Map<String, ApprovalMode> = emptyMap(),
    val approvalReviewers: Map<String, String> = emptyMap(),
    /** 会话内已批准“以后同类操作不再询问”的操作名，仅对该会话生效。 */
    val approvalGrants: Map<String, List<String>> = emptyMap(),
    /** 屏幕动作后等待界面稳定的毫秒数；点击、返回、打开应用后读取节点前生效。 */
    val screenSettleMs: Int = 350,
    val approvalReviewerId: String? = null,
    val searchAppsEnabled: Boolean = true,
    val openAppsEnabled: Boolean = true,
    val alarmEnabled: Boolean = true,
    val calendarEnabled: Boolean = true,
    val skillCreationEnabled: Boolean = true,
    val skillDeletionEnabled: Boolean = true,
    val enabledCapabilityTypes: Set<CapabilityType> = CapabilityType.entries.toSet(),
    val capabilities: List<CapabilityConfig> = emptyList(),
)
enum class ChatFailure { IMAGE_INPUT_REJECTED, CONFIGURATION, CAPABILITY_CONFIGURATION, CAPABILITY_CONFLICT, TOOLS_UNAVAILABLE, AUTHENTICATION, RATE_LIMIT, CONTEXT_LIMIT, WEB_UNAVAILABLE, REQUEST_REJECTED, NETWORK, RESPONSE_TIMEOUT, RESPONSE, PROTOCOL_OUTPUT, STORAGE }
data class ChatSnapshot(
    val ready: Boolean = false,
    val conversations: List<Conversation> = emptyList(),
    val activeId: String? = null,
    val settings: AiSettings = AiSettings(),
    val busyIds: Set<String> = emptySet(),
    val conversationFailures: Map<String, ChatFailure> = emptyMap(),
    val failure: ChatFailure? = null,
    val failedId: String? = null,
    val savingSettings: Boolean = false,
    /** 单项能力开关的在途保存，不影响其他控件的启用状态和颜色。 */
    val pendingCapabilitySettings: Set<String> = emptySet(),
    val attachments: Map<String, List<String>> = emptyMap(),
    val confirmations: Map<String, ActionConfirmation> = emptyMap(),
    val protocols: List<AiProtocol> = emptyList(),
    val inspection: ProfileInspection = ProfileInspection(),
    val capabilityInspection: CapabilityInspection = CapabilityInspection(),
    val webInspection: WebSearchInspection = WebSearchInspection(),
) {
    val busyId: String? get() = activeId?.takeIf { it in busyIds }
    val active: Conversation? get() = conversations.firstOrNull { it.id == activeId }
}
