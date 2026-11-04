package com.agentlab.bex.layer06_common.model

import java.util.UUID

enum class ReasoningSupport { UNKNOWN, SUPPORTED, UNSUPPORTED }
enum class CapabilitySource { UNKNOWN, METADATA, PROBE, USER }
enum class ReasoningDialect { NONE, OPENAI, DEEPSEEK, QWEN, OPENROUTER }
/** 请求协议与厂商品牌、思考参数格式分别保存。 */
enum class ConversationProtocol { OPENAI_CHAT_COMPLETIONS, OPENAI_RESPONSES, ANTHROPIC_MESSAGES }
/** A saved connection. model is its last-used/default model, not a fixed binding. */
data class ModelProfile(
    val id: String = UUID.randomUUID().toString(), val name: String = "",
    val providerId: String = "custom", val baseUrl: String = "", val apiKey: String = "",
    val model: String = "", val dialect: ReasoningDialect = ReasoningDialect.NONE,
    val reasoning: ReasoningSupport = ReasoningSupport.UNKNOWN,
    val capabilitySource: CapabilitySource = CapabilitySource.UNKNOWN,
    val thinkingEfforts: List<ThinkingEffort>? = null,
    val explicitOff: Boolean = false,
    val protocol: ConversationProtocol = ConversationProtocol.OPENAI_CHAT_COMPLETIONS,
    val anthropicVersion: String = "2023-06-01",
    /** 空值为自动匹配，generic 为通用图标；仅影响展示，不参与连接指纹。 */
    val logoKey: String = "",
)
data class ProviderPreset(val id: String, val name: String, val baseUrl: String, val dialect: ReasoningDialect,
    val protocol: ConversationProtocol = ConversationProtocol.OPENAI_CHAT_COMPLETIONS)
data class RemoteModel(val id: String, val reasoning: ReasoningSupport = ReasoningSupport.UNKNOWN,
    val source: CapabilitySource = CapabilitySource.UNKNOWN,
    val thinkingEfforts: List<ThinkingEffort>? = null, val explicitOff: Boolean = false, val checkedAt: Long = 0L)
enum class InspectionAction { MODELS, CONNECTION, REASONING }
data class ProfileInspection(
    val token: String = "", val action: InspectionAction? = null, val busy: Boolean = false,
    val models: List<RemoteModel> = emptyList(), val connected: Boolean? = null,
    val reasoning: ReasoningSupport? = null, val failure: ChatFailure? = null,
    val selectedModel: RemoteModel? = null,
)
fun AiSettings.selectProfile(list: List<ModelProfile>, selected: String?): AiSettings {
    val connections = list.map { if (it.name == it.connectionName()) it else it.copy(name = it.connectionName()) }
    val profile = connections.firstOrNull { it.id == selected } ?: connections.firstOrNull()
    val selected = copy(profiles = connections, selectedProfileId = profile?.id,
        provider = profile?.providerId ?: "", model = profile?.model ?: "", apiKey = profile?.apiKey ?: "",
        configuredModels = list.map { it.model },
        thinking = if (profile?.reasoning == ReasoningSupport.UNSUPPORTED) ThinkingEffort.OFF else thinking)
    return if (selected.thinking in selected.thinkingOptions()) selected else selected.copy(thinking = selected.thinkingOptions().first())
}

fun AiSettings.thinkingOptions(): List<ThinkingEffort> {
    val profile = profiles.firstOrNull { it.id == selectedProfileId } ?: return listOf(ThinkingEffort.OFF)
    profile.thinkingEfforts?.takeIf { it.isNotEmpty() }?.let { return it }
    return listOf(ThinkingEffort.OFF)
}

/** A connection-specific catalogue; credentials are never used as a plain storage key. */
data class ModelCatalog(val connectionKey: String, val models: List<RemoteModel>, val updatedAt: Long)
fun ModelProfile.catalogKey(): String {
    val identity = listOf(providerId.trim(), baseUrl.trim().trimEnd('/'), apiKey.trim(), protocol.name, dialect.name,
        if (protocol == ConversationProtocol.ANTHROPIC_MESSAGES) anthropicVersion else "").joinToString("\u0000")
    return java.security.MessageDigest.getInstance("SHA-256").digest(identity.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
}
fun AiSettings.cachedModels(profile: ModelProfile): List<RemoteModel> =
    catalogs.firstOrNull { it.connectionKey == profile.catalogKey() }?.models.orEmpty()
fun ModelProfile.withModel(model: RemoteModel): ModelProfile = copy(model = model.id, reasoning = model.reasoning,
    capabilitySource = model.source, thinkingEfforts = model.thinkingEfforts, explicitOff = model.explicitOff)

/** User-defined aliases are independent of provider and model IDs. */
fun ModelProfile.connectionName(): String = name.takeIf { it.isNotBlank() } ?: providerId
fun AiSettings.modelsForConnection(connection: ModelProfile): List<RemoteModel> {
    val models = cachedModels(connection)
    return if (models.isNotEmpty()) models else connection.model.takeIf { it.isNotBlank() }?.let {
        listOf(RemoteModel(it, connection.reasoning, connection.capabilitySource, connection.thinkingEfforts, connection.explicitOff))
    }.orEmpty()
}
