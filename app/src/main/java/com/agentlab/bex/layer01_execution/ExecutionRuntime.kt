package com.agentlab.bex.layer01_execution

import com.agentlab.bex.layer03_agent.AgentGateway
import com.agentlab.bex.layer03_agent.protocol.AiException
import com.agentlab.bex.layer03_agent.protocol.AgentProgress
import com.agentlab.bex.layer03_agent.protocol.ConnectionValidation
import com.agentlab.bex.layer04_agent_tools.CapabilityCatalog
import com.agentlab.bex.layer04_agent_tools.capabilities.skillmanagement.src.SkillMutationResult
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer07_storage.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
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
    lateinit var screen: ScreenCoordinator
        private set
    fun bindScreen(value: ScreenCoordinator) { screen = value }
    fun stopScreenOwner(conversation: String, turn: String) {
        if(liveConversations[conversation]?.value?.executionStatus?.messageId == turn) replyJobs[conversation]?.cancel()
        scope.launch { try { if(turn.isNotBlank()) { val record = agentRecords?.get("tasks", turn)?.let { org.json.JSONObject(it) }; if(record?.optString("status") in setOf("QUEUED", "RUNNING")) persistentTasks?.cancel(conversation, turn) } } catch(e: CancellationException) { throw e } catch(e: Exception) { ExecutionLog.record(conversation, turn, "screen-stop", "FAILED", e) } }
    }
    fun stopConversation(id: String) {
        val turn = liveConversations[id]?.value?.executionStatus?.messageId
        if (::screen.isInitialized && turn != null) screen.abortTurn(id, turn)
        replyJobs[id]?.cancel()
    }
    fun resumeScreen() { scope.launch {
        try {
            val pendingTask = screen.state.value ?: return@launch
            if (pendingTask.conversation in mutable.value.busyIds) return@launch
            val task = screen.resume() ?: return@launch
            select(task.conversation)
            send("继续当前已有屏幕任务，目标摘要：" + task.goal + "；授权应用：" + task.packages.joinToString(",") + "。不要重新创建任务。用户接管已结束，必须重新观察，不沿用旧节点或坐标；若BEX在前台，先返回任务授权的目标应用。")
        } catch(e: CancellationException) { throw e } catch(e: Exception) { ExecutionLog.record(stage="screen-resume", outcome="FAILED", error=e) }
    } }
    fun confirmScreen(success: Boolean, learn: Boolean) { scope.launch { try { screen.confirm(success, learn) } catch(e: CancellationException) { throw e } catch(e: Exception) { ExecutionLog.record(stage="screen-confirm", outcome="FAILED", error=e) } } }
    suspend fun screenRecords(namespace: String, offset: Int = 0): Map<String, String> { require(namespace == "screen-tasks" || namespace == "screen-experiences" || namespace.startsWith("screen-events:")); return agentRecords?.page(namespace, if(namespace.startsWith("screen-events:")) 400 else 32, offset).orEmpty() }
    fun deleteScreenRun(id: String) { scope.launch { try {
        if(screen.state.value?.id == id) return@launch
        agentRecords?.list("screen-events:" + id)?.keys?.forEach { agentRecords?.delete("screen-events:" + id, it) }
        agentRecords?.delete("screen-tasks", id)
    } catch(e: CancellationException) { throw e } catch(e: Exception) { ExecutionLog.record(stage="screen-record-delete", outcome="FAILED", error=e) } } }
    fun deleteScreenExperience(id: String) { scope.launch { try { agentRecords?.delete("screen-experiences", id) } catch(e: CancellationException) { throw e } catch(e: Exception) { ExecutionLog.record(stage="screen-experience-delete", outcome="FAILED", error=e) } } }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val storageLock = Mutex()
    private val draftLock = Mutex()
    private val draftRevisions = mutableMapOf<String, Long>()
    private fun draftKey(id: String) = if(mutable.value.conversations.firstOrNull { it.id == id }?.messages?.isEmpty() == true) "new" else id
    suspend fun loadDraft(id: String): String {
        val key = draftKey(id); val revision = draftRevisions[key] ?: 0L
        val text = agentRecords?.get("chat-drafts", key).orEmpty()
        return if(draftKey(id) == key && (draftRevisions[key] ?: 0L) == revision) text else ""
    }
    fun saveDraft(id: String, text: String) {
        if(id.isBlank() || text.length > 60_000) return
        val key = draftKey(id); val revision = (draftRevisions[key] ?: 0) + 1; draftRevisions[key] = revision
        scope.launch { draftLock.withLock {
            if(draftRevisions[key] != revision) return@withLock
            try { if(text.isEmpty()) agentRecords?.delete("chat-drafts", key) else agentRecords?.put("chat-drafts", key, text) }
            catch(e: CancellationException) { throw e } catch(e: Exception) { ExecutionLog.record(stage="draft-storage", outcome="FAILED", error=e) }
        } }
    }
    private val settingsLock = Mutex()
    private var inspectionJob: Job? = null
    private var capabilityInspectionJob: Job? = null
    private val titleJobs = mutableMapOf<String, Job>()
    private val replyJobs = mutableMapOf<String, Job>()
    private val liveConversations = mutableMapOf<String, MutableStateFlow<ChatLiveSnapshot>>()
    val presets get() = agent.presets
    val protocols get() = agent.protocols
    private val mutable = MutableStateFlow(ChatSnapshot(settings = AiSettings(themeMode = settingsStore.startupThemeMode())))
    val state = mutable.asStateFlow()
    fun liveState(id: String): kotlinx.coroutines.flow.StateFlow<ChatLiveSnapshot> =
        liveConversations.getOrPut(id) { MutableStateFlow(ChatLiveSnapshot()) }
    var approvalResolved: suspend (ActionConfirmation) -> Unit = {}
    private val approvalLocks = mutableMapOf<String, Mutex>()
    var approvalOverlay: (ActionConfirmation) -> AutoCloseable? = { null }
    var approvalNotice: suspend (ActionConfirmation) -> Unit = {}
    private var agentRecords: RecordRepository? = null
    private var persistentTasks: TaskActions? = null
    fun bindAgentRecords(records: RecordRepository, tasks: TaskActions) { agentRecords = records; persistentTasks = tasks }
    fun agentRecordChanges(): kotlinx.coroutines.flow.Flow<String> = agentRecords?.changes ?: kotlinx.coroutines.flow.emptyFlow()
    suspend fun loadAgentRecords(conversation: String): Pair<Map<String, String>, Map<String, String>> = withContext(Dispatchers.IO) {
        val records = requireNotNull(agentRecords)
        records.list("tasks").filterValues { org.json.JSONObject(it).optString("conversation") == conversation } to records.list("memory")
    }
    fun deleteSavedTask(conversation: String, id: String) { scope.launch {
        try {
            val records = requireNotNull(agentRecords)
            val task = org.json.JSONObject(requireNotNull(records.get("tasks", id)))
            require(task.optString("conversation") == conversation && task.optString("status") !in setOf("QUEUED", "RUNNING"))
            records.delete("tasks", id)
        } catch(e: CancellationException) { throw e } catch(e: Exception) { ExecutionLog.record(conversation,id,"task-record-delete","FAILED",e) }
    } }
    fun deleteSavedMemory(id: String) { scope.launch { try { agentRecords?.delete("memory", id) } catch(e: Exception) { ExecutionLog.record(stage="memory-delete", outcome="FAILED", error=e) } } }
    fun cancelSavedTask(conversation: String, id: String) { scope.launch { try { persistentTasks?.cancel(conversation,id) } catch(e: Exception) { ExecutionLog.record(conversation, id, "task-cancel", "FAILED", e) } } }
    private val confirmationWaiters = mutableMapOf<String, CompletableDeferred<ConfirmationResolution?>>()
    /** 批准结论按轮次累积，正式回答落盘时并入消息；不进入模型请求。 */
    private val turnApprovals = mutableMapOf<String, MutableList<ApprovalRecord>>()
    private fun recordApproval(turnId: String?, record: ApprovalRecord) {
        if (turnId.isNullOrBlank()) return
        val records = turnApprovals.getOrPut(turnId) { mutableListOf() }
        if (records.size < 64) records.add(record)
    }
    private fun takeApprovals(turnId: String?): List<ApprovalRecord> =
        if (turnId.isNullOrBlank()) emptyList() else turnApprovals.remove(turnId).orEmpty()

    suspend fun requestActionConfirmation(conversationId: String, turnId: String, operation: String,
        fields: Map<String, String>, choices: List<ConfirmationChoice> = emptyList()): String? = withContext(Dispatchers.Main.immediate) {
        withTimeoutOrNull(300_000) {
            approvalLocks.getOrPut(conversationId) { Mutex() }.withLock { awaitActionConfirmation(conversationId, turnId, operation, fields, choices) }
        }
    }
    private suspend fun awaitActionConfirmation(conversationId: String, turnId: String, operation: String,
        fields: Map<String, String>, choices: List<ConfirmationChoice>): String? = withContext(Dispatchers.Main.immediate) {
        currentCoroutineContext().ensureActive()
        check(mutable.value.conversations.any { it.id == conversationId })
        check(conversationId !in mutable.value.confirmations)
        val policy = mutable.value.let { state -> state.settings.forConversation(state.conversations.firstOrNull { it.id == conversationId }) }
        if (choices.size <= 1) {
            if (policy.approvalMode == ApprovalMode.ALLOW) return@withContext choices.firstOrNull()?.id ?: "confirm"
            // 本对话已记住该操作：直接放行，结论仍然留痕。
            if (policy.approvalGranted(conversationId, operation)) {
                recordApproval(turnId, ApprovalRecord(operation, ApprovalOutcome.GRANTED))
                ExecutionLog.record(conversationId, turnId, "confirmation:$operation", "GRANTED")
                return@withContext choices.firstOrNull()?.id ?: "confirm"
            }
            if (policy.approvalMode == ApprovalMode.REVIEW && fields["preview_truncated"] != "true") {
                val scheduledIntent = agentRecords?.get("tasks", turnId)?.let { org.json.JSONObject(it).optString("question") }
                val intent = scheduledIntent ?: mutable.value.conversations.first { it.id == conversationId }.messages.lastOrNull { it.role == ChatRole.USER }?.text.orEmpty()
                val reviewedFields = if (choices.size == 1) fields + ("target" to choices.single().label) else fields
                val decision = agent.reviewAction(operation, reviewedFields, intent, policy)
                ExecutionLog.record(conversationId, turnId, "approval-review:$operation", decision)
                if (decision == "allow") {
                    recordApproval(turnId, ApprovalRecord(operation, ApprovalOutcome.REVIEW_ALLOWED))
                    return@withContext choices.firstOrNull()?.id ?: "confirm"
                }
                if (decision == "deny") {
                    recordApproval(turnId, ApprovalRecord(operation, ApprovalOutcome.REVIEW_DENIED))
                    throw SecurityException("APPROVAL_REVIEW_DENIED: 审查模型拒绝了此次操作")
                }
            }
        }
        val request = ActionConfirmation(java.util.UUID.randomUUID().toString(), conversationId, turnId, operation, fields, choices)
        val answer = CompletableDeferred<ConfirmationResolution?>()
        confirmationWaiters[request.id] = answer
        mutable.value = mutable.value.copy(confirmations = mutable.value.confirmations + (conversationId to request))
        ExecutionLog.record(conversationId, turnId, "confirmation:$operation", "WAITING_USER")
        var overlay: AutoCloseable? = null
        try {
            overlay = runCatching { approvalOverlay(request) }.getOrNull()
            runCatching { approvalNotice(request) }
            val resolution = withTimeoutOrNull(300_000) { answer.await() }
            val outcome = when {
                resolution == null -> ApprovalOutcome.AUTO_DECLINED
                resolution.choice == null -> if (resolution.automatic) ApprovalOutcome.AUTO_DECLINED else ApprovalOutcome.DECLINED
                else -> ApprovalOutcome.APPROVED
            }
            recordApproval(turnId, ApprovalRecord(operation, outcome))
            if (resolution?.choice != null && resolution.grantForConversation) grantApproval(conversationId, operation)
            ExecutionLog.record(conversationId, turnId, "confirmation:$operation", when (outcome) {
                ApprovalOutcome.APPROVED -> if (resolution?.grantForConversation == true) "APPROVED_GRANTED" else "APPROVED"
                ApprovalOutcome.DECLINED -> "USER_DECLINED"
                ApprovalOutcome.AUTO_DECLINED -> "AUTO_DECLINED"
                else -> outcome.name
            })
            resolution?.choice
        } finally {
            runCatching { overlay?.close() }
            confirmationWaiters.remove(request.id)
            if (mutable.value.confirmations[conversationId]?.id == request.id)
                mutable.value = mutable.value.copy(confirmations = mutable.value.confirmations - conversationId)
            answer.cancel()
            withContext(NonCancellable) { runCatching { approvalResolved(request) } }
        }
    }

    private fun validChoice(request: ActionConfirmation, choice: String?): Boolean =
        choice == null || request.choices.isEmpty() || request.choices.any { it.id == choice }

    fun resolveScreenConfirmation(id: String, resolution: ConfirmationResolution) {
        val request = mutable.value.confirmations.values.firstOrNull { it.id == id } ?: return
        if (request.conversationId != screen.state.value?.conversation || !validChoice(request, resolution.choice)) return
        if (confirmationWaiters[id]?.complete(resolution) == true)
            mutable.value = mutable.value.copy(confirmations = mutable.value.confirmations - request.conversationId)
    }
    fun resolveActionConfirmation(id: String, resolution: ConfirmationResolution) {
        val request = mutable.value.confirmations[mutable.value.activeId] ?: return
        if (request.id != id || !validChoice(request, resolution.choice)) return
        if (confirmationWaiters[id]?.complete(resolution) == true && mutable.value.confirmations[request.conversationId]?.id == id)
            mutable.value = mutable.value.copy(confirmations = mutable.value.confirmations - request.conversationId)
    }

    /** 仅记录“同一操作名”，不扩大到整个能力；上限避免设置文件无限增长。 */
    private fun grantApproval(conversation: String, operation: String) {
        val current = mutable.value
        val existing = current.settings.approvalGrants[conversation].orEmpty()
        if (operation in existing) return
        saveApprovalSettings(conversation, current.settings.copy(
            approvalGrants = current.settings.approvalGrants + (conversation to (existing + operation).takeLast(32))))
    }
    fun clearApprovalGrants() {
        val conversation = mutable.value.activeId ?: return
        val current = mutable.value
        if (!current.settings.approvalGrants.containsKey(conversation)) return
        saveApprovalSettings(conversation, current.settings.copy(approvalGrants = current.settings.approvalGrants - conversation))
    }
    /** 批准设置先改内存再落盘：本轮后续同类调用立即生效，落盘失败只影响下次启动的记忆。 */
    private fun saveApprovalSettings(conversation: String, updated: AiSettings) {
        mutable.value = mutable.value.copy(settings = updated)
        scope.launch {
            try { settingsLock.withLock { withContext(Dispatchers.IO) { settingsStore.save(updated) } } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { ExecutionLog.record(conversation, stage = "approval-settings", outcome = "FAILED", error = e) }
        }
    }

    fun setApprovalMode(mode: ApprovalMode) {
        val conversation = mutable.value.activeId ?: return
        updateCapabilitySetting("approval-mode") { it.copy(approvalModes = it.approvalModes + (conversation to mode)) }
    }
    fun setApprovalReviewer(id: String) {
        val conversation = mutable.value.activeId ?: return
        updateCapabilitySetting("approval-reviewer") { it.copy(approvalReviewers = it.approvalReviewers + (conversation to id)) }
    }
    init {
        agent.authorizeTool = { call, conversation, turn, settings ->
            val facts = if(::screen.isInitialized) screen.approvalFacts(conversation, turn, call) else null
            requestActionConfirmation(requireNotNull(conversation), requireNotNull(turn), call.name,
                (facts?.let { mapOf("device_context" to it) } ?: emptyMap()) + mapOf("operation" to call.name, "arguments" to com.agentlab.bex.layer04_agent_tools.ToolInvocationPreview.sanitize(call.arguments, settings), "preview_truncated" to (call.arguments.length > 12_000).toString())) != null
        }
        reload()
    }
    fun reload() {
        if (mutable.value.ready) return
        mutable.value = mutable.value.copy(failure = null)
        scope.launch {
            try {
                val loadedConversations = listOf(Conversation()) + withContext(Dispatchers.IO) { chats.load() }.filter { it.messages.isNotEmpty() }
                val settings = withContext(Dispatchers.IO) { runCatching { settingsStore.load() } }
                val loadedSettings = settings.getOrDefault(AiSettings(themeMode = mutable.value.settings.themeMode))
                val conversations = loadedConversations.map { chat ->
                    if (chat.selection == null && settings.isSuccess) chat.copy(selection = loadedSettings.conversationSelection()) else chat
                }
                if (settings.isSuccess && conversations != loadedConversations) persist(conversations)
                mutable.value = ChatSnapshot(
                    ready = true,
                    protocols = agent.protocols,
                    conversations = conversations,
                    activeId = conversations.first().id,
                    settings = loadedSettings,
                    failure = if (settings.isFailure) ChatFailure.STORAGE else null,
                )
            } catch (e: Exception) { mutable.value = mutable.value.copy(failure = ChatFailure.STORAGE) }
        }
    }
    private val checkpoints = mutableMapOf<String, ChatMessage>()
    private suspend fun persist(conversations: List<Conversation>) = storageLock.withLock {
        val current = if (mutable.value.ready) mutable.value.conversations else conversations
        val durable = current.filter { it.messages.isNotEmpty() }.map { chat ->
            checkpoints[chat.id]?.takeIf { partial -> chat.messages.none { it.id == partial.id } }?.let { chat.copy(messages = chat.messages + it) } ?: chat
        }
        withContext(Dispatchers.IO) { chats.save(durable) }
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
        val chat = Conversation(selection = current.settings.conversationSelection())
        mutable.value = current.copy(conversations = listOf(chat) + current.conversations, activeId = chat.id)
        saveHistory()
    }
    fun delete(id: String) {
        if (!mutable.value.ready || id in mutable.value.busyIds) return
        val remaining = mutable.value.conversations.filterNot { it.id == id }.ifEmpty { listOf(Conversation(selection = mutable.value.settings.conversationSelection())) }
        mutable.value = mutable.value.copy(conversations = remaining,
            activeId = if (mutable.value.activeId == id) remaining.first().id else mutable.value.activeId)
        titleJobs.remove(id)?.cancel()
        scope.launch {
            try {
                agentRecords?.list("tasks")?.forEach { (taskId, raw) ->
                    val task = org.json.JSONObject(raw)
                    if (task.optString("conversation") == id && task.optString("status") in setOf("QUEUED", "RUNNING")) persistentTasks?.cancel(id, taskId)
                }
            } catch(e: CancellationException) { throw e } catch(e: Exception) { ExecutionLog.record(id, stage="conversation-task-cleanup", outcome="FAILED", error=e) }
        }
        liveConversations.remove(id)
        // 会话级批准设置随会话删除，避免设置文件残留无效记录。
        if (mutable.value.settings.let { it.approvalModes.containsKey(id) || it.approvalReviewers.containsKey(id) || it.approvalGrants.containsKey(id) })
            updateCapabilitySetting("approval-cleanup") { settings ->
                settings.copy(approvalModes = settings.approvalModes - id, approvalReviewers = settings.approvalReviewers - id,
                    approvalGrants = settings.approvalGrants - id)
            }
        mutable.value = mutable.value.copy(conversationFailures = mutable.value.conversationFailures - id)
        saveHistory()
    }
    private fun saveHistory() {
        val snapshot = mutable.value.conversations
        scope.launch { try { persist(snapshot) } catch (e: Exception) {
            ExecutionLog.record(stage = "history-storage", outcome = "FAILED", error = e)
            mutable.value = mutable.value.copy(failure = ChatFailure.STORAGE)
        } }
    }
    fun saveSettings(settings: AiSettings, onSaved: () -> Unit) {
        if (!mutable.value.ready || mutable.value.savingSettings) return
        val baseline = mutable.value.settings
        val normalized = settings.selectProfile(settings.profiles, settings.selectedProfileId)
        if (!AppearanceKey.valid(normalized.appearance)) {
            mutable.value = mutable.value.copy(failure = ChatFailure.CONFIGURATION); return
        }
        mutable.value = mutable.value.copy(savingSettings = true, failure = null)
        scope.launch {
            var saved = false
            try {
                settingsLock.withLock {
                    val latest = mutable.value.settings
                    // 表单保存只覆盖本次实际修改，保留排队期间已经提交的独立开关。
                    val merged = normalized.copy(catalogs = latest.catalogs,
                        themeMode = if (normalized.themeMode != baseline.themeMode) normalized.themeMode else latest.themeMode,
                        approvalModes = if (normalized.approvalModes != baseline.approvalModes) normalized.approvalModes else latest.approvalModes,
                        approvalReviewers = if (normalized.approvalReviewers != baseline.approvalReviewers) normalized.approvalReviewers else latest.approvalReviewers,
                        approvalGrants = if (normalized.approvalGrants != baseline.approvalGrants) normalized.approvalGrants else latest.approvalGrants,
                        approvalMode = if (normalized.approvalMode != baseline.approvalMode) normalized.approvalMode else latest.approvalMode,
                        approvalReviewerId = if (normalized.approvalReviewerId != baseline.approvalReviewerId) normalized.approvalReviewerId else latest.approvalReviewerId,
                        searchAppsEnabled = if (normalized.searchAppsEnabled != baseline.searchAppsEnabled) normalized.searchAppsEnabled else latest.searchAppsEnabled,
                        openAppsEnabled = if (normalized.openAppsEnabled != baseline.openAppsEnabled) normalized.openAppsEnabled else latest.openAppsEnabled,
                        alarmEnabled = if (normalized.alarmEnabled != baseline.alarmEnabled) normalized.alarmEnabled else latest.alarmEnabled,
                        calendarEnabled = if (normalized.calendarEnabled != baseline.calendarEnabled) normalized.calendarEnabled else latest.calendarEnabled,
                        commandLineEnabled = if (normalized.commandLineEnabled != baseline.commandLineEnabled)
                            normalized.commandLineEnabled else latest.commandLineEnabled,
                        screenSettleMs = if (normalized.screenSettleMs != baseline.screenSettleMs)
                            normalized.screenSettleMs else latest.screenSettleMs,
                        skillCreationEnabled = if (normalized.skillCreationEnabled != baseline.skillCreationEnabled)
                            normalized.skillCreationEnabled else latest.skillCreationEnabled,
                        skillDeletionEnabled = if (normalized.skillDeletionEnabled != baseline.skillDeletionEnabled)
                            normalized.skillDeletionEnabled else latest.skillDeletionEnabled,
                        webSearchAndReadEnabled = if (normalized.webSearchAndReadEnabled != baseline.webSearchAndReadEnabled)
                            normalized.webSearchAndReadEnabled else latest.webSearchAndReadEnabled,
                        enabledCapabilityTypes = if (normalized.enabledCapabilityTypes != baseline.enabledCapabilityTypes)
                            normalized.enabledCapabilityTypes else latest.enabledCapabilityTypes,
                        capabilities = mergeCapabilityDrafts(baseline.capabilities, normalized.capabilities, latest.capabilities))
                    withContext(Dispatchers.IO) { settingsStore.save(merged) }
                    mutable.value = mutable.value.copy(settings = merged, failure = null)
                }
                saved = true
            } catch (_: CapabilityConflict) { mutable.value = mutable.value.copy(failure = ChatFailure.CAPABILITY_CONFLICT)
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { mutable.value = mutable.value.copy(failure = ChatFailure.STORAGE)
            } finally { mutable.value = mutable.value.copy(savingSettings = false) }
            if (saved) onSaved()
        }
    }
    fun setWebSearchAndRead(enabled: Boolean) {
        updateCapabilitySetting(CapabilitySettingKey.WEB_SEARCH) { latest ->
            require(!enabled || latest.webSearch.selected?.tested == true)
            latest.copy(webSearchAndReadEnabled = enabled)
        }
    }
    private var webInspectionJob: Job? = null
    private var verifiedWebSource: WebSearchSource? = null
    fun cancelWebInspection() {
        webInspectionJob?.cancel()
        verifiedWebSource = null
        mutable.value = mutable.value.copy(webInspection = WebSearchInspection())
    }
    fun inspectWebSource(source: WebSearchSource, token: String) {
        cancelWebInspection()
        mutable.value = mutable.value.copy(webInspection = WebSearchInspection(token, busy = true))
        webInspectionJob = scope.launch {
            try {
                CapabilityCatalog.inspectWebSource(source, mutable.value.settings)
                if (mutable.value.webInspection.token == token) {
                    verifiedWebSource = source.copy(tested = true)
                    mutable.value = mutable.value.copy(webInspection = WebSearchInspection(token, success = true))
                }
            } catch (e: TimeoutCancellationException) {
                if (mutable.value.webInspection.token == token) mutable.value = mutable.value.copy(
                    webInspection = WebSearchInspection(token, failure = ChatFailure.NETWORK))
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) {
                if (mutable.value.webInspection.token == token) mutable.value = mutable.value.copy(
                    webInspection = WebSearchInspection(token, failure = (e as? AiException)?.failure ?: ChatFailure.CAPABILITY_CONFIGURATION))
            }
        }
    }
    fun saveWebSource(source: WebSearchSource, onSaved: () -> Unit) {
        val normalized = source.copy(name = source.name.trim(), baseUrl = source.baseUrl.trim().trimEnd('/'), apiKey = source.apiKey.trim(), tested = true)
        val web = mutable.value.settings.webSearch
        val existing = web.sources.firstOrNull { it.id == source.id }
        val sameConnection = existing?.tested == true && existing.copy(name = normalized.name) == normalized
        if (normalized.name.isBlank() || normalized.name.length > 128 ||
            (!sameConnection && verifiedWebSource?.copy(name = normalized.name) != normalized)) {
            mutable.value = mutable.value.copy(failure = ChatFailure.CAPABILITY_CONFIGURATION); return
        }
        val sources = if (existing == null) web.sources + normalized else web.sources.map { if (it.id == normalized.id) normalized else it }
        saveSettings(mutable.value.settings.copy(webSearch = web.copy(sources = sources, selectedId = web.selectedId?.takeIf { id -> sources.any { it.id == id && it.tested } } ?: normalized.id)), onSaved)
    }
    fun selectWebSource(id: String) {
        val web = mutable.value.settings.webSearch
        if (web.selectedId == id || web.sources.none { it.id == id && it.tested }) return
        saveSettings(mutable.value.settings.copy(webSearch = web.copy(selectedId = id))) {}
    }
    fun deleteWebSource(id: String, onSaved: () -> Unit) {
        val web = mutable.value.settings.webSearch
        val remaining = web.sources.filterNot { it.id == id }
        saveSettings(mutable.value.settings.copy(webSearch = web.copy(sources = remaining,
            selectedId = if (web.selectedId == id) remaining.firstOrNull { it.tested }?.id else web.selectedId)), onSaved)
    }
    fun setCapabilityType(type: CapabilityType, enabled: Boolean) {
        updateCapabilitySetting(CapabilitySettingKey.type(type)) { latest ->
            latest.copy(enabledCapabilityTypes = if (enabled) latest.enabledCapabilityTypes + type else latest.enabledCapabilityTypes - type)
        }
    }
    fun setSearchApps(enabled: Boolean) {
        updateCapabilitySetting(CapabilitySettingKey.SEARCH_APPS) { latest -> latest.copy(searchAppsEnabled = enabled) }
    }
    fun setOpenApps(enabled: Boolean) {
        updateCapabilitySetting(CapabilitySettingKey.OPEN_APP) { latest -> latest.copy(openAppsEnabled = enabled) }
    }

    fun setAlarm(enabled: Boolean) {
        updateCapabilitySetting(CapabilitySettingKey.ALARM) { latest -> latest.copy(alarmEnabled = enabled) }
    }
    fun setCalendar(enabled: Boolean) {
        updateCapabilitySetting(CapabilitySettingKey.CALENDAR) { latest -> latest.copy(calendarEnabled = enabled) }
    }

    fun setCommandLine(enabled: Boolean) {
        updateCapabilitySetting(CapabilitySettingKey.COMMAND_LINE) { latest -> latest.copy(commandLineEnabled = enabled) }
    }
    /** 屏幕动作后的界面稳定等待，属于设备差异设置，全局生效。 */
    fun setScreenSettle(millis: Int) {
        val value = millis.coerceIn(0, 8_000)
        updateCapabilitySetting("screen-settle") { latest -> latest.copy(screenSettleMs = value) }
    }
    fun setSkillCreation(enabled: Boolean) {
        updateCapabilitySetting(CapabilitySettingKey.CREATE_SKILL) { latest -> latest.copy(skillCreationEnabled = enabled) }
    }
    fun setSkillDeletion(enabled: Boolean) {
        updateCapabilitySetting(CapabilitySettingKey.DELETE_SKILL) { latest -> latest.copy(skillDeletionEnabled = enabled) }
    }
    fun setCapabilityEnabled(id: String, enabled: Boolean) {
        updateCapabilitySetting(CapabilitySettingKey.custom(id)) { latest ->
            val config = latest.capabilities.firstOrNull { it.id == id } ?: throw IllegalArgumentException("能力不存在")
            require(config.type != CapabilityType.FUNCTION_CALL)
            require(!enabled || (if (config.type == CapabilityType.SKILL) CapabilityCatalog.validSkill(config) else CapabilityCatalog.valid(config)) &&
                (config.type != CapabilityType.MCP || config.operations.isNotEmpty()))
            latest.copy(capabilities = latest.capabilities.map { if (it.id == id) it.copy(enabled = enabled) else it })
        }
    }

    /** 只标记当前开关，在锁内基于最新配置更新，避免多个开关连续点击时相互覆盖。 */
    private fun updateCapabilitySetting(key: String, update: (AiSettings) -> AiSettings) {
        val current = mutable.value
        if (!current.ready || current.savingSettings || key in current.pendingCapabilitySettings) return
        mutable.value = current.copy(pendingCapabilitySettings = current.pendingCapabilitySettings + key, failure = null)
        scope.launch {
            try {
                settingsLock.withLock {
                    val latest = mutable.value.settings
                    val updated = update(latest)
                    if (updated != latest) {
                        withContext(Dispatchers.IO) { settingsStore.save(updated) }
                        mutable.value = mutable.value.copy(settings = updated, failure = null)
                    }
                }
            } catch (e: CancellationException) { throw e
            } catch (_: IllegalArgumentException) {
                mutable.value = mutable.value.copy(failure = ChatFailure.CAPABILITY_CONFIGURATION)
            } catch (_: Exception) {
                mutable.value = mutable.value.copy(failure = ChatFailure.STORAGE)
            } finally {
                mutable.value = mutable.value.copy(pendingCapabilitySettings = mutable.value.pendingCapabilitySettings - key)
            }
        }
    }
    fun saveCapability(config: CapabilityConfig, existing: Boolean = false, onSaved: () -> Unit = {}) {
        val current = mutable.value.settings
        if (existing && current.capabilities.none { it.id == config.id }) {
            mutable.value = mutable.value.copy(failure = ChatFailure.CAPABILITY_CONFLICT); return
        }
        val normalized = config.copy(name = config.name.trim(), operation = config.operation.trim(), endpoint = config.endpoint.trim())
        val duplicate = normalized.type != CapabilityType.MCP && (normalized.operation in CapabilityCatalog.reservedOperations || normalized.operation.startsWith("mcp_") ||
            current.capabilities.any { it.id != config.id && it.type == CapabilityType.SKILL && it.operation == normalized.operation })
        if (!CapabilityCatalog.valid(normalized) || duplicate || (normalized.type == CapabilityType.MCP && normalized.enabled && normalized.operations.isEmpty()) ||
            (current.capabilities.size >= 100 && current.capabilities.none { it.id == config.id })) {
            mutable.value = mutable.value.copy(failure = ChatFailure.CAPABILITY_CONFIGURATION); return
        }
        val configs = if (current.capabilities.any { it.id == config.id }) current.capabilities.map { if (it.id == config.id) normalized else it }
            else current.capabilities + normalized
        saveSettings(current.copy(capabilities = configs), onSaved)
    }
    fun deleteCapability(id: String, onDeleted: () -> Unit = {}) {
        saveSettings(mutable.value.settings.copy(capabilities = mutable.value.settings.capabilities.filterNot { it.id == id }), onDeleted)
    }

    /** 工具回调切到执行层主调度器，在同一设置锁内验证、落盘并发布最新技能列表。 */
    suspend fun createSkillFromAgent(skill: CapabilityConfig): SkillMutationResult = withContext(Dispatchers.Main.immediate) {
        try {
            settingsLock.withLock {
                val latest = mutable.value.settings
                if (!mutable.value.ready || !latest.skillCreationEnabled || !latest.capabilityEnabled(CapabilityType.FUNCTION_CALL))
                    return@withLock SkillMutationResult(error = "TOOL_DISABLED")
                if (!CapabilityCatalog.validSkill(skill)) return@withLock SkillMutationResult(error = "INVALID_SKILL")
                latest.capabilities.firstOrNull { it.type == CapabilityType.SKILL && it.operation == skill.operation }?.let { current ->
                    // 同一内容的创建重试幂等，不覆盖用户已有技能。
                    return@withLock if (current.name == skill.name && current.description == skill.description &&
                        current.skillContent == skill.skillContent && current.enabled == skill.enabled)
                        SkillMutationResult(current) else SkillMutationResult(error = "SKILL_ALREADY_EXISTS")
                }
                if (latest.capabilities.any { it.id == skill.id }) return@withLock SkillMutationResult(error = "SKILL_ID_CONFLICT")
                if (latest.capabilities.size >= 100) return@withLock SkillMutationResult(error = "SKILL_LIMIT_REACHED")
                commitSkillSettings(latest.copy(capabilities = latest.capabilities + skill))
                SkillMutationResult(skill, changed = true)
            }
        } catch (e: CancellationException) { throw e
        } catch (_: Exception) {
            mutable.value = mutable.value.copy(failure = ChatFailure.STORAGE)
            SkillMutationResult(error = "SKILL_STORAGE_ERROR")
        }
    }

    suspend fun deleteSkillFromAgent(identifier: String): SkillMutationResult = withContext(Dispatchers.Main.immediate) {
        try {
            settingsLock.withLock {
                val latest = mutable.value.settings
                if (!mutable.value.ready || !latest.skillDeletionEnabled || !latest.capabilityEnabled(CapabilityType.FUNCTION_CALL))
                    return@withLock SkillMutationResult(error = "TOOL_DISABLED")
                val skills = latest.capabilities.filter { it.type == CapabilityType.SKILL }
                val exact = skills.filter { it.id == identifier || it.operation == identifier }
                val matches = exact.ifEmpty { skills.filter { it.name == identifier } }
                if (matches.isEmpty()) return@withLock SkillMutationResult(error = "SKILL_NOT_FOUND")
                if (matches.size != 1) return@withLock SkillMutationResult(error = "SKILL_IDENTIFIER_AMBIGUOUS")
                val skill = matches.single()
                commitSkillSettings(latest.copy(capabilities = latest.capabilities.filterNot { it.id == skill.id }))
                SkillMutationResult(skill, changed = true)
            }
        } catch (e: CancellationException) { throw e
        } catch (_: Exception) {
            mutable.value = mutable.value.copy(failure = ChatFailure.STORAGE)
            SkillMutationResult(error = "SKILL_STORAGE_ERROR")
        }
    }

    /** 落盘开始后完成提交与状态发布，避免写入成功但内存未更新；此操作不自动重试。 */
    private suspend fun commitSkillSettings(updated: AiSettings) {
        currentCoroutineContext().ensureActive()
        withContext(NonCancellable) {
            withContext(Dispatchers.IO) { settingsStore.save(updated) }
            mutable.value = mutable.value.copy(settings = updated, failure = null)
        }
    }

    /** 三方合并保留并发新增/删除；用户未编辑的旧项不能覆盖或复活最新记录。 */
    private fun mergeCapabilityDrafts(baseline: List<CapabilityConfig>, requested: List<CapabilityConfig>,
        latest: List<CapabilityConfig>): List<CapabilityConfig> {
        val before = baseline.associateBy { it.id }
        val desired = requested.associateBy { it.id }
        val current = latest.associateBy { it.id }
        val removed = before.keys - desired.keys
        requested.forEach { config ->
            if (config.id in before && config.id !in current && config != before[config.id]) throw CapabilityConflict()
            val previous = before[config.id]
            val stored = current[config.id]
            if (previous != null && stored != null && config != previous && stored != previous && config != stored &&
                stored.copy(enabled = previous.enabled) != previous) throw CapabilityConflict()
        }
        val merged = latest.filterNot { it.id in removed }.map { config ->
            val update = desired[config.id]
            val previous = before[config.id]
            if (update != null && previous != null && update != previous)
                update.copy(enabled = if (update.enabled == previous.enabled) config.enabled else update.enabled)
            else config
        }
        return merged + requested.filter { it.id !in before && it.id !in current }
    }

    private class CapabilityConflict : Exception()
    fun inspectCapability(config: CapabilityConfig, token: String) {
        capabilityInspectionJob?.cancel()
        mutable.value = mutable.value.copy(capabilityInspection = CapabilityInspection(token, busy = true))
        val settings = mutable.value.settings
        capabilityInspectionJob = scope.launch {
            try {
                val operations = CapabilityCatalog.inspectMcp(config, settings)
                if (mutable.value.capabilityInspection.token == token) mutable.value = mutable.value.copy(
                    capabilityInspection = CapabilityInspection(token, operations = operations, success = true))
            } catch (e: TimeoutCancellationException) {
                if (mutable.value.capabilityInspection.token == token) mutable.value = mutable.value.copy(
                    capabilityInspection = CapabilityInspection(token, failure = ChatFailure.NETWORK))
            } catch (e: CancellationException) { throw e
            } catch (_: Exception) {
                if (mutable.value.capabilityInspection.token == token) mutable.value = mutable.value.copy(
                    capabilityInspection = CapabilityInspection(token, failure = ChatFailure.RESPONSE))
            }
        }
    }
    fun cancelCapabilityInspection() {
        capabilityInspectionJob?.cancel()
        mutable.value = mutable.value.copy(capabilityInspection = CapabilityInspection(), failure = null)
    }
    fun selectLanguage(language: UiLanguage) {
        saveSettings(mutable.value.settings.copy(language = language)) {}
    }
    fun selectThemeMode(mode: UiThemeMode) {
        if (mode != mutable.value.settings.themeMode) saveSettings(mutable.value.settings.copy(themeMode = mode)) {}
    }
    private fun saveConversationSelection(selection: ConversationSelection) {
        val id = mutable.value.activeId ?: return
        mutable.value = mutable.value.copy(conversations = mutable.value.conversations.map {
            if (it.id == id) it.copy(selection = selection) else it
        })
        saveHistory()
    }
    fun selectModel(connectionId: String, modelId: String) {
        val settings = mutable.value.settings.forConversation(mutable.value.active)
        val connection = settings.profiles.firstOrNull { it.id == connectionId } ?: return
        val model = settings.modelsForConnection(connection).firstOrNull { it.id == modelId } ?: return
        val selected = settings.selectProfile(settings.profiles.map { if (it.id == connectionId) it.withModel(model) else it }, connectionId)
        saveConversationSelection(selected.conversationSelection())
    }
    fun setDefaultModel(connectionId: String, modelId: String) {
        val settings = mutable.value.settings
        val connection = settings.profiles.firstOrNull { it.id == connectionId } ?: return
        val model = settings.modelsForConnection(connection).firstOrNull { it.id == modelId } ?: return
        saveSettings(settings.selectProfile(settings.profiles.map { if (it.id == connectionId) it.withModel(model) else it }, connectionId)) {}
    }
    fun saveAppearance(values: Map<String, Float>, onSaved: () -> Unit = {}) {
        saveSettings(mutable.value.settings.copy(appearance = values.toMap()), onSaved)
    }
    fun resetAppearance(onSaved: () -> Unit) {
        saveSettings(mutable.value.settings.copy(appearance = emptyMap(), themeMode = UiThemeMode.SYSTEM), onSaved)
    }
    fun saveProfile(profile: ModelProfile, onSaved: () -> Unit) {
        val normalized = profile.copy(name = profile.name.trim(), model = profile.model.trim(),
            baseUrl = profile.baseUrl.trim().trimEnd('/'), apiKey = profile.apiKey.trim(), providerId = profile.providerId.trim())
        if (normalized.name.isBlank() || !ConnectionValidation.valid(normalized)) {
            mutable.value = mutable.value.copy(failure = ChatFailure.CONFIGURATION); return
        }
        val settings = mutable.value.settings
        val profiles = if (settings.profiles.any { it.id == profile.id }) settings.profiles.map { if (it.id == profile.id) normalized else it }
            else settings.profiles + normalized
        val updated = settings.selectProfile(profiles, settings.selectedProfileId ?: normalized.id)
        saveSettings(updated) {
            // 首次配置连接时，尚未选择模型的空会话取得初始默认值。
            mutable.value = mutable.value.copy(conversations = mutable.value.conversations.map { chat ->
                if (chat.selection?.connectionId == null && chat.messages.isEmpty()) chat.copy(selection = updated.conversationSelection()) else chat
            })
            saveHistory()
            onSaved()
        }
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
                    // 发布成功之前保存发现结果，包括尚未保存的连接草稿。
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
        val settings = mutable.value.settings.forConversation(mutable.value.active)
        if (thinking !in settings.thinkingOptions() || thinking == settings.thinking) return
        saveConversationSelection(settings.conversationSelection().copy(thinking = thinking))
    }
    fun attachDocument(id: String, path: String) {
        if (mutable.value.conversations.none { it.id == id }) return
        mutable.value = mutable.value.copy(attachments = mutable.value.attachments + (id to (mutable.value.attachments[id].orEmpty() + path).takeLast(10)))
    }
    fun removeAttachment(id: String, path: String) {
        mutable.value = mutable.value.copy(attachments = mutable.value.attachments + (id to mutable.value.attachments[id].orEmpty().filterNot { it == path }))
    }
    fun send(text: String) {
        val current = mutable.value
        val active = current.active ?: return
        if (!current.ready || active.id in current.busyIds || text.isBlank()) return
        if (current.settings.forConversation(active).apiKey.isBlank()) { mutable.value = current.copy(failure = ChatFailure.CONFIGURATION); return }
        saveDraft(active.id, "")
        val attachments = current.attachments[active.id].orEmpty()
        val content = text.trim() + if (attachments.isEmpty()) "" else "\n\n[User supplied workspace attachments]\n" + attachments.joinToString("\n")
        mutable.value = mutable.value.copy(attachments = mutable.value.attachments - active.id)
        start(active.copy(messages = active.messages + ChatMessage(role = ChatRole.USER, text = content)))
    }
    fun retry() {
        val active = mutable.value.active ?: return
        if (active.id !in mutable.value.busyIds) {
            val retry = active.copy(messages = active.messages.dropLastWhile { it.delivery != MessageDelivery.COMPLETE })
            if (retry.messages.lastOrNull()?.role == ChatRole.USER) start(retry)
        }
    }
    private fun requestTitle(chat: Conversation, settings: AiSettings) {
        if (chat.title.isNotBlank() || titleJobs.containsKey(chat.id)) return
        val question = chat.messages.firstOrNull { it.role == ChatRole.USER }?.text ?: return
        val job = scope.launch(start = CoroutineStart.LAZY) {
            try {
                ExecutionLog.record(chat.id, stage = "title", outcome = "STARTED")
                val title = withTimeout(30_000) { agent.title(question, settings) }
                if (title.isNotBlank() && mutable.value.conversations.any { it.id == chat.id }) {
                    mutable.value = mutable.value.copy(conversations = mutable.value.conversations.map { if (it.id == chat.id) it.copy(title = title) else it })
                    saveHistory()
                }
                ExecutionLog.record(chat.id, stage = "title", outcome = "COMPLETED")
            } catch (e: CancellationException) {
                ExecutionLog.record(chat.id, stage = "title", outcome = "CANCELLED", error = e); throw e
            } catch (e: Exception) { ExecutionLog.record(chat.id, stage = "title", outcome = "FAILED", error = e) }
            finally { titleJobs.remove(chat.id) }
        }
        titleJobs[chat.id] = job
        job.start()
    }
    private fun start(chat: Conversation) {
        val startedAt = System.nanoTime()
        val settings = mutable.value.settings.forConversation(chat)
        val messageId = java.util.UUID.randomUUID().toString()
        if(::screen.isInitialized) screen.bindResumedTurn(chat.id, messageId)
        ExecutionLog.record(chat.id, messageId, "turn", "STARTED")
        val mutableLive = liveConversations.getOrPut(chat.id) { MutableStateFlow(ChatLiveSnapshot()) }
        mutableLive.value = ChatLiveSnapshot(ConversationExecutionStatus(chat.id, messageId))
        mutable.value = mutable.value.copy(conversations = mutable.value.conversations.map { if (it.id == chat.id) chat else it },
            busyIds = mutable.value.busyIds + chat.id, failure = null, failedId = null,
            conversationFailures = mutable.value.conversationFailures - chat.id)
        requestTitle(chat, settings)
        val job = scope.launch(start = CoroutineStart.LAZY) {
            // IO 线程只投递快照；主线程合并更新，限制重组频率且不积压 token 事件。
            val progress = Channel<AgentProgress>(Channel.CONFLATED)
            val latest = java.util.concurrent.atomic.AtomicReference<AgentProgress?>()
            var lastCheckpoint = 0L
            // 屏幕任务收尾时用它决定结果卡片是否展示，因此需要本轮最终答复。
            var settledReply: String? = null
            val renderer = launch {
                for (update in progress) {
                    if (chat.id in mutable.value.busyIds) mutableLive.value = ChatLiveSnapshot(
                        ConversationExecutionStatus(chat.id, messageId, update.phase, update.tools), update.message)
                    update.message?.let { partial ->
                        checkpoints[chat.id] = partial.copy(delivery = MessageDelivery.STREAMING)
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastCheckpoint >= 1000) {
                            lastCheckpoint = now
                            try { persist(mutable.value.conversations) }
                            catch (e: CancellationException) { throw e }
                            catch (e: Exception) { ExecutionLog.record(chat.id, messageId, "checkpoint", "FAILED", e) }
                        }
                    }
                    delay(50)
                }
            }
            try {
                try { persist(mutable.value.conversations) } catch (e: Exception) { throw AiException(ChatFailure.STORAGE) }
                val reply = agent.reply(chat.messages.filter { it.delivery == MessageDelivery.COMPLETE }, settings, messageId, conversationId = chat.id) { latest.set(it); progress.trySend(it) }
                    .copy(durationMs = (System.nanoTime() - startedAt) / 1_000_000, approvals = takeApprovals(messageId))
                settledReply = reply.text
                renderer.cancelAndJoin()
                val updated = mutable.value.conversations.map { if (it.id == chat.id) it.copy(messages = it.messages + reply) else it }
                // 完整回答已收到后，保存和状态发布一起完成，停止按钮不会打断落盘。
                withContext(NonCancellable) {
                    // 先发布正式消息，再移除同 ID 临时消息，避免列表短暂缺行而收缩。
                    mutable.value = mutable.value.copy(conversations = updated)
                    mutableLive.value = ChatLiveSnapshot()
                    ExecutionLog.record(chat.id, messageId, "persistence", "STARTED")
                    try { persist(updated) } catch (e: Exception) { throw AiException(ChatFailure.STORAGE) }
                }
                ExecutionLog.record(chat.id, messageId, "turn", "COMPLETED")
            } catch (e: CancellationException) {
                if (::screen.isInitialized) screen.abortTurn(chat.id, messageId)
                ExecutionLog.record(chat.id, messageId, "turn", "CANCELLED", e)
                mutableLive.value = ChatLiveSnapshot(ConversationExecutionStatus(chat.id, messageId,
                    ConversationPhase.CANCELLED, latest.get()?.tools.orEmpty()))
                throw e
            } catch (e: Exception) {
                if (::screen.isInitialized) screen.abortTurn(chat.id, messageId)
                ExecutionLog.record(chat.id, messageId, "turn", "FAILED", e)
                mutableLive.value = ChatLiveSnapshot(ConversationExecutionStatus(chat.id, messageId,
                    ConversationPhase.FAILED, latest.get()?.tools.orEmpty()))
                mutable.value = mutable.value.copy(conversationFailures = mutable.value.conversationFailures +
                    (chat.id to ((e as? AiException)?.failure ?: ChatFailure.RESPONSE)))
            } finally {
                progress.close(); renderer.cancel()
                withContext(NonCancellable) {
                    renderer.join()
                    val partial = latest.get()?.message
                    if (partial != null && mutable.value.conversations.any { it.id == chat.id && it.messages.none { message -> message.id == messageId } }) {
                        val interrupted = partial.copy(delivery = MessageDelivery.INTERRUPTED, toolExecutions = latest.get()?.tools.orEmpty().map { if (it.active) it.copy(phase = ToolExecutionPhase.CANCELLED) else it },
                            approvals = takeApprovals(messageId))
                        mutable.value = mutable.value.copy(conversations = mutable.value.conversations.map { if (it.id == chat.id) it.copy(messages = it.messages + interrupted) else it })
                        checkpoints.remove(chat.id)
                        try { persist(mutable.value.conversations) } catch (e: Exception) { ExecutionLog.record(chat.id, messageId, "checkpoint", "FAILED", e) }
                    }
                    checkpoints.remove(chat.id)
                    turnApprovals.remove(messageId)
                }
                mutableLive.value = mutableLive.value.copy(message = null)
                mutable.value = mutable.value.copy(busyIds = mutable.value.busyIds - chat.id)
                replyJobs.remove(chat.id)
                if (::screen.isInitialized) withContext(NonCancellable) { try { screen.settle(chat.id, messageId, settledReply) } catch(e: Exception) { ExecutionLog.record(chat.id, stage="screen-settle", outcome="FAILED", error=e) } }
            }
        }
        replyJobs[chat.id] = job
        job.start()
    }
    /** 取消当前轮关闭连接，并保存已收到的公开内容，标记中断供重试。 */
    fun stopReply() {
        val id = mutable.value.activeId ?: return
        stopConversation(id)
        val mutableLive = liveConversations[id] ?: return
        val current = mutableLive.value.executionStatus ?: return
        mutableLive.value = ChatLiveSnapshot(current.copy(phase = ConversationPhase.CANCELLED,
            tools = current.tools.map { if (it.active) it.copy(phase = ToolExecutionPhase.RELEASING) else it }))
    }
}
