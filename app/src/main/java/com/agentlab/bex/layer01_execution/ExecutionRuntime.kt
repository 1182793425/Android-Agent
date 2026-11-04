package com.agentlab.bex.layer01_execution

import com.agentlab.bex.layer04_agent.AgentGateway
import com.agentlab.bex.layer04_agent.protocol.AiException
import com.agentlab.bex.layer04_agent.connections.CompatibleAiConnection
import com.agentlab.bex.layer05_common.model.*
import com.agentlab.bex.layer07_storage.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 进程级任务入口：UI 不直接访问 Agent、凭据或数据库。网络返回始终归属发起会话。 */
class ExecutionRuntime(
    private val agent: AgentGateway,
    private val chats: ChatStorage,
    private val settingsStore: AiSettingsStorage,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val storageLock = Mutex()
    private val settingsLock = Mutex()
    private var inspectionJob: Job? = null
    val presets get() = agent.presets
    private val mutable = MutableStateFlow(ChatSnapshot())
    val state = mutable.asStateFlow()
    init { reload() }
    fun reload() {
        if (mutable.value.ready) return
        mutable.value = mutable.value.copy(failure = null)
        scope.launch {
            try {
                val conversations = withContext(Dispatchers.IO) { chats.load() }.ifEmpty { listOf(Conversation()) }
                val settings = withContext(Dispatchers.IO) { runCatching { settingsStore.load() } }
                mutable.value = ChatSnapshot(
                    ready = true,
                    providers = agent.providers,
                    conversations = conversations,
                    activeId = conversations.first().id,
                    settings = settings.getOrDefault(AiSettings()),
                    failure = if (settings.isFailure) ChatFailure.STORAGE else null,
                )
            } catch (e: Exception) { mutable.value = ChatSnapshot(failure = ChatFailure.STORAGE) }
        }
    }
    private suspend fun persist(conversations: List<Conversation>) = storageLock.withLock {
        withContext(Dispatchers.IO) { chats.save(conversations) }
    }
    fun select(id: String) {
        if (mutable.value.activeId == id) return
        if (mutable.value.conversations.any { it.id == id }) mutable.value = mutable.value.copy(activeId = id)
    }
    fun newConversation() {
        val current = mutable.value
        if (!current.ready) return
        // 空白会话尚未开始，重复的新建命令不再生成记录。
        if (current.active?.messages?.isEmpty() == true) return
        // 已有空白会话优先复用，不因切换或连续点击累积空记录。
        val empty = current.conversations.firstOrNull { it.messages.isEmpty() }
        if (empty != null) {
            mutable.value = current.copy(activeId = empty.id)
            return
        }
        val chat = Conversation()
        mutable.value = current.copy(conversations = listOf(chat) + current.conversations, activeId = chat.id)
        saveHistory()
    }
    fun delete(id: String) {
        if (!mutable.value.ready || mutable.value.busyId == id) return
        val remaining = mutable.value.conversations.filterNot { it.id == id }.ifEmpty { listOf(Conversation()) }
        mutable.value = mutable.value.copy(conversations = remaining,
            activeId = if (mutable.value.activeId == id) remaining.first().id else mutable.value.activeId)
        saveHistory()
    }
    private fun saveHistory() {
        val snapshot = mutable.value.conversations
        scope.launch { try { persist(snapshot) } catch (e: Exception) { mutable.value = mutable.value.copy(failure = ChatFailure.STORAGE) } }
    }
    fun saveSettings(settings: AiSettings, onSaved: () -> Unit) {
        if (!mutable.value.ready || mutable.value.savingSettings) return
        val normalized = settings.selectProfile(settings.profiles, settings.selectedProfileId)
        if (!AppearanceKey.valid(normalized.appearance)) {
            mutable.value = mutable.value.copy(failure = ChatFailure.CONFIGURATION); return
        }
        mutable.value = mutable.value.copy(savingSettings = true, failure = null)
        scope.launch {
            var saved = false
            try {
                settingsLock.withLock {
                    val merged = normalized.copy(catalogs = mutable.value.settings.catalogs)
                    withContext(Dispatchers.IO) { settingsStore.save(merged) }
                    mutable.value = mutable.value.copy(settings = merged, failure = null)
                }
                saved = true
            } catch (e: Exception) { mutable.value = mutable.value.copy(failure = ChatFailure.STORAGE)
            } finally { mutable.value = mutable.value.copy(savingSettings = false) }
            if (saved) onSaved()
        }
    }
    fun setWebSearchAndRead(enabled: Boolean) {
        if (enabled == mutable.value.settings.webSearchAndReadEnabled) return
        saveSettings(mutable.value.settings.copy(webSearchAndReadEnabled = enabled)) {}
    }
    fun selectLanguage(language: UiLanguage) {
        saveSettings(mutable.value.settings.copy(language = language)) {}
    }
    fun selectModel(connectionId: String, modelId: String) {
        val settings = mutable.value.settings
        if (mutable.value.savingSettings) return
        val connection = settings.profiles.firstOrNull { it.id == connectionId } ?: return
        if (settings.selectedProfileId == connectionId && connection.model == modelId) return
        val model = settings.modelsForConnection(connection).firstOrNull { it.id == modelId } ?: return
        val selected = connection.withModel(model)
        val profiles = settings.profiles.map { if (it.id == connectionId) selected else it }
        saveSettings(settings.selectProfile(profiles, connectionId)) {
            if (model.checkedAt == 0L) inspectProfile(selected, InspectionAction.REASONING, java.util.UUID.randomUUID().toString())
        }
    }
    fun saveAppearance(values: Map<String, Float>, onSaved: () -> Unit = {}) {
        saveSettings(mutable.value.settings.copy(appearance = values.toMap()), onSaved)
    }
    fun saveProfile(profile: ModelProfile, onSaved: () -> Unit) {
        val normalized = profile.copy(name = profile.name.trim(), model = profile.model.trim(),
            baseUrl = profile.baseUrl.trim().trimEnd('/'), apiKey = profile.apiKey.trim(), providerId = profile.providerId.trim())
        if (normalized.name.isBlank() || !CompatibleAiConnection.valid(normalized)) {
            mutable.value = mutable.value.copy(failure = ChatFailure.CONFIGURATION); return
        }
        val settings = mutable.value.settings
        val profiles = if (settings.profiles.any { it.id == profile.id }) settings.profiles.map { if (it.id == profile.id) normalized else it }
            else settings.profiles + normalized
        saveSettings(settings.selectProfile(profiles, settings.selectedProfileId ?: normalized.id), onSaved)
    }
    fun deleteProfile(id: String, onDeleted: () -> Unit = {}) {
        val settings = mutable.value.settings
        saveSettings(settings.selectProfile(settings.profiles.filterNot { it.id == id }, settings.selectedProfileId), onDeleted)
    }
    fun inspectProfile(profile: ModelProfile, action: InspectionAction, token: String) {
        if (mutable.value.inspection.busy && mutable.value.inspection.token == token) return
        val cached = mutable.value.settings.cachedModels(profile).firstOrNull { it.id == profile.model && it.checkedAt > 0L }
        if (action == InspectionAction.REASONING && cached != null) {
            mutable.value = mutable.value.copy(inspection = ProfileInspection(token, action, connected = true, reasoning = cached.reasoning, selectedModel = cached))
            return
        }
        inspectionJob?.cancel()
        mutable.value = mutable.value.copy(inspection = ProfileInspection(token, action, busy = true))
        inspectionJob = scope.launch {
            try {
                var result = agent.inspect(profile, action, token)
                if (result.models.isNotEmpty() || result.selectedModel?.checkedAt?.let { it > 0L } == true) {
                    // Persist successful discovery before publishing success, including unsaved new profiles.
                    withContext(NonCancellable) {
                        settingsLock.withLock {
                            val latest = mutable.value.settings
                            val previous = latest.cachedModels(profile)
                            val discovered = if (result.models.isNotEmpty()) result.models else previous
                            val checked = result.selectedModel?.takeIf { it.checkedAt > 0L }
                            val models = discovered.map { model ->
                                when {
                                    checked?.id == model.id -> checked
                                    model.checkedAt > 0L -> model
                                    else -> previous.firstOrNull { it.id == model.id && it.checkedAt > 0L } ?: model
                                }
                            }.let { models -> if (checked != null && models.none { it.id == checked.id }) models + checked else models }
                            val catalog = ModelCatalog(profile.catalogKey(), models, System.currentTimeMillis())
                            val profiles = latest.profiles.map { connection ->
                                if (checked != null && connection.id == profile.id && connection.model == checked.id && connection.catalogKey() == catalog.connectionKey)
                                    connection.withModel(checked) else connection
                            }
                            val updated = latest.copy(catalogs = latest.catalogs.filterNot { it.connectionKey == catalog.connectionKey } + catalog)
                                .selectProfile(profiles, latest.selectedProfileId)
                            try {
                                withContext(Dispatchers.IO) { settingsStore.save(updated) }
                                mutable.value = mutable.value.copy(settings = updated)
                                if (result.models.isNotEmpty()) result = result.copy(models = models)
                            } catch (e: Exception) { result = result.copy(failure = ChatFailure.STORAGE) }
                        }
                    }
                }
                if (mutable.value.inspection.token == token) mutable.value = mutable.value.copy(inspection = result)
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                if (mutable.value.inspection.token == token) mutable.value = mutable.value.copy(inspection = ProfileInspection(token, action,
                    failure = (e as? AiException)?.failure ?: ChatFailure.RESPONSE))
            }
        }
    }
    fun selectThinking(thinking: ThinkingEffort) {
        if (thinking !in mutable.value.settings.thinkingOptions() || thinking == mutable.value.settings.thinking) return
        saveSettings(mutable.value.settings.copy(thinking = thinking)) {}
    }
    fun send(text: String) {
        val current = mutable.value
        val active = current.active ?: return
        if (!current.ready || current.busyId != null || text.isBlank()) return
        if (current.settings.apiKey.isBlank()) { mutable.value = current.copy(failure = ChatFailure.CONFIGURATION); return }
        // 失败的用户消息保留原位，必须重试该轮，不能堆叠未回答的问题。
        if (active.messages.lastOrNull()?.role == ChatRole.USER) return
        start(active.copy(messages = active.messages + ChatMessage(role = ChatRole.USER, text = text.trim())))
    }
    fun retry() {
        val active = mutable.value.active ?: return
        if (mutable.value.busyId == null && active.messages.lastOrNull()?.role == ChatRole.USER) start(active)
    }
    private fun start(chat: Conversation) {
        val settings = mutable.value.settings
        mutable.value = mutable.value.copy(conversations = mutable.value.conversations.map { if (it.id == chat.id) chat else it },
            busyId = chat.id, failure = null, failedId = null)
        scope.launch {
            try {
                try { persist(mutable.value.conversations) } catch (e: Exception) { throw AiException(ChatFailure.STORAGE) }
                val reply = agent.reply(chat.messages, settings)
                val updated = mutable.value.conversations.map { if (it.id == chat.id) it.copy(messages = it.messages + reply) else it }
                mutable.value = mutable.value.copy(conversations = updated)
                try { persist(updated) } catch (e: Exception) { throw AiException(ChatFailure.STORAGE) }
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                mutable.value = mutable.value.copy(failure = (e as? AiException)?.failure ?: ChatFailure.RESPONSE, failedId = chat.id)
            } finally { mutable.value = mutable.value.copy(busyId = null) }
        }
    }
}
