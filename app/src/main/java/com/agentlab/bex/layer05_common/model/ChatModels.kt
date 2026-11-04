package com.agentlab.bex.layer05_common.model

import java.util.UUID

enum class ChatRole { SYSTEM, USER, ASSISTANT }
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
)
data class Conversation(
    val id: String = UUID.randomUUID().toString(),
    val messages: List<ChatMessage> = emptyList(),
)
enum class UiLanguage(val tag: String) { CN("zh-CN"), EN("en") }

enum class ThinkingEffort { OFF, ON, MINIMAL, LOW, MEDIUM, HIGH, XHIGH, MAX }

data class AiProvider(val id: String, val name: String)

data class AiSettings(
    val provider: String = "deepseek",
    val model: String = "deepseek-flash",
    val apiKey: String = "",
    val configuredModels: List<String> = listOf(model),
    val thinking: ThinkingEffort = ThinkingEffort.OFF,
    val language: UiLanguage = UiLanguage.CN,
    val profiles: List<ModelProfile> = emptyList(),
    val selectedProfileId: String? = null,
    val appearance: Map<String, Float> = emptyMap(),
    val catalogs: List<ModelCatalog> = emptyList(),
    val webSearchAndReadEnabled: Boolean = false,
)
enum class ChatFailure { CONFIGURATION, AUTHENTICATION, RATE_LIMIT, CONTEXT_LIMIT, WEB_UNAVAILABLE, REQUEST_REJECTED, NETWORK, RESPONSE, STORAGE }
data class ChatSnapshot(
    val ready: Boolean = false,
    val conversations: List<Conversation> = emptyList(),
    val activeId: String? = null,
    val settings: AiSettings = AiSettings(),
    val busyId: String? = null,
    val failure: ChatFailure? = null,
    val failedId: String? = null,
    val savingSettings: Boolean = false,
    val providers: List<AiProvider> = emptyList(),
    val inspection: ProfileInspection = ProfileInspection(),
) {
    val active: Conversation? get() = conversations.firstOrNull { it.id == activeId }
}
