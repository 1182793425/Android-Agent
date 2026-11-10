package com.agentlab.bex.layer02_ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import android.text.format.DateFormat
import java.util.Date
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer01_execution.ExecutionRuntime
import com.agentlab.bex.layer02_ui.chat.ReplySourcesPage
import com.agentlab.bex.layer02_ui.chat.ConversationDetails
import com.agentlab.bex.layer02_ui.chat.ChatScreen
import com.agentlab.bex.layer02_ui.settings.SettingsScreen
import com.agentlab.bex.layer02_ui.startup.BexStartupScreen
import com.agentlab.bex.layer02_ui.sidebar.sidebarGreeting
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.*

@Composable
fun BexApp(runtime: ExecutionRuntime, onOpenSource: () -> Boolean, onOpenWebPage: (String) -> Boolean, onPickFile: () -> Unit, onPickFolder: () -> Unit, onVoiceInput: () -> Unit) {
    val snapshot by runtime.state.collectAsState()
    var screenOpen by rememberSaveable { mutableStateOf(false) }
    var recordsOpen by rememberSaveable { mutableStateOf(false) }
    var recordsConversation by rememberSaveable { mutableStateOf("") }
    var sourceMessageId by rememberSaveable { mutableStateOf<String?>(null) }
    var sourceChatId by rememberSaveable { mutableStateOf<String?>(null) }
    var retainedSourceMessage by remember { mutableStateOf<ChatMessage?>(null) }
    val sourceMessage = snapshot.conversations.firstOrNull { it.id == sourceChatId }?.messages?.firstOrNull { it.id == sourceMessageId }
    SideEffect { if (sourceMessage != null) retainedSourceMessage = sourceMessage }
    var detailsId by rememberSaveable { mutableStateOf<String?>(null) }
    var retainedDetailsId by remember { mutableStateOf<String?>(null) }
    SideEffect { if (detailsId != null) retainedDetailsId = detailsId }
    var drawerOpen by remember { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }
    var settingsSettled by remember { mutableStateOf(false) }
    var deleteId by remember { mutableStateOf<String?>(null) }
    var aboutOpen by remember { mutableStateOf(false) }
    var startupFinished by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    BexBackHandler {
        when {
            screenOpen -> { screenOpen = false; true }
            recordsOpen -> { recordsOpen = false; true }
            sourceMessageId != null -> { sourceMessageId = null; true }
            detailsId != null -> { detailsId = null; true }
            settingsOpen -> { settingsOpen = false; true }
            drawerOpen -> { drawerOpen = false; true }
            else -> false
        }
    }
    Box(Modifier.fillMaxSize()) {
        if (snapshot.ready) {
            Box(Modifier.fillMaxSize()) {
                // 聊天舞台不因设置页或侧栏切换而卸载，草稿、光标与滚动状态原位保留。
                val chatInteractive = startupFinished && !settingsOpen && !drawerOpen && detailsId == null && sourceMessageId == null && !recordsOpen && !screenOpen
                BexRetainedPage(settingsOpen && settingsSettled, Modifier.fillMaxSize().then(if (!chatInteractive) Modifier.clearAndSetSemantics {} else Modifier)) {
                    ChatScreen(snapshot.copy(settings = snapshot.settings.forConversation(snapshot.active),
                        failure = snapshot.conversationFailures[snapshot.activeId] ?: snapshot.failure), runtime.liveState(snapshot.activeId.orEmpty()), runtime::send, runtime::newConversation, { drawerOpen = true }, runtime::retry,
                        onModel = runtime::selectModel, onThinking = runtime::selectThinking, onDraftChange = runtime::saveDraft, loadDraft = runtime::loadDraft, onWebSearch = runtime::setWebSearchAndRead,
                        onPickFile = onPickFile, onPickFolder = onPickFolder, onVoiceInput = onVoiceInput, onRemoveAttachment = runtime::removeAttachment,
                        onApprovalMode = runtime::setApprovalMode, onReviewer = runtime::setApprovalReviewer,
                        onResolveConfirmation = runtime::resolveActionConfirmation,
                        onSources = { sourceChatId = snapshot.activeId; sourceMessageId = it.id; retainedSourceMessage = it },
                        onDetails = { detailsId = snapshot.activeId }, interactive = chatInteractive, onOpenWebPage = onOpenWebPage, onStop = runtime::stopReply)
                }
            }
        }
        BexRetainedPage(settingsOpen && settingsSettled, Modifier.fillMaxSize().then(if (settingsOpen) Modifier.clearAndSetSemantics {} else Modifier)) {
            BexDrawer(open = drawerOpen, backEnabled = !settingsOpen, onDismiss = { drawerOpen = false }) {
                BexSidebar(
                    recentTitle = stringResource(R.string.sidebar_recent),
                    header = {
                        val greeting = sidebarGreeting(active = drawerOpen && !settingsOpen)
                        BexSidebarBrand(greeting, onLogoClick = { aboutOpen = true })
                    },
                    recent = {
                        items(snapshot.conversations.filter { it.messages.isNotEmpty() }, key = { "chat:${it.id}" }, contentType = { "recent" }) { chat ->
                            val timestamp = chat.messages.lastOrNull()?.createdAt ?: 0L
                            val time = remember(context, timestamp) {
                                if (timestamp > 0L) DateFormat.getTimeFormat(context).format(Date(timestamp)) else null
                            }
                            BexSidebarRecent(
                                title = chat.title.ifBlank { chat.messages.firstOrNull { it.role == ChatRole.USER }?.text?.take(80).orEmpty() }.takeIf { it.isNotBlank() }
                                    ?: stringResource(R.string.chat_new_conversation), time = time,
                                selected = chat.id == snapshot.activeId,
                                onClick = {
                                    if (snapshot.activeId != chat.id) runtime.select(chat.id)
                                    drawerOpen = false
                                },
                                onLongClick = if (chat.id in snapshot.busyIds) null else {
                                    { deleteId = chat.id }
                                },
                            )
                        }
                    },
                    footer = {
                        BexSidebarAction(stringResource(R.string.screen_access_title), R.drawable.ic_lightbulb, { screenOpen = true; drawerOpen = false }, Modifier.weight(1f))
                        BexSidebarAction(stringResource(R.string.agent_records), R.drawable.ic_file, {
                            recordsConversation = snapshot.activeId.orEmpty(); recordsOpen = true; drawerOpen = false
                        }, Modifier.weight(1f))
                        BexSidebarAction(stringResource(R.string.settings_title), R.drawable.ic_settings,
                            { settingsOpen = true }, Modifier.weight(1f))
                    },
                )
            }
        }
        BexPageOverlay(visible = settingsOpen, onBack = { settingsOpen = false },
            onOpened = { settingsSettled = true }, onClosed = { settingsSettled = false }) {
            SettingsScreen(snapshot, runtime, active = settingsOpen, onBack = { settingsOpen = false }, onOpenSource = onOpenSource, preparePages = settingsSettled)
        }
        BexPageOverlay(visible = detailsId != null, onBack = { detailsId = null }, onClosed = { retainedDetailsId = null }) {
            snapshot.conversations.firstOrNull { it.id == (detailsId ?: retainedDetailsId) }?.let { chat ->
                ConversationDetails(chat, snapshot.settings, runtime.liveState(chat.id), onBack = { detailsId = null })
            }
        }
        BexPageOverlay(visible = sourceMessageId != null, onBack = { sourceMessageId = null },
            onClosed = { retainedSourceMessage = null; sourceChatId = null }) {
            (sourceMessage ?: retainedSourceMessage)?.let { message ->
                ReplySourcesPage(message, onBack = { sourceMessageId = null }, onOpenWebPage = onOpenWebPage)
            }
        }
        BexPageOverlay(visible = screenOpen, onBack = { screenOpen = false }) {
            com.agentlab.bex.layer02_ui.chat.ScreenTaskPage(runtime, screenOpen) { screenOpen = false }
        }
        BexPageOverlay(visible = recordsOpen, onBack = { recordsOpen = false }) {
            com.agentlab.bex.layer02_ui.chat.AgentRecordsPage(runtime, recordsConversation, recordsOpen) { recordsOpen = false }
        }
        if (!startupFinished || !snapshot.ready) BexStartupScreen(snapshot.ready, snapshot.failure,
            onRetry = runtime::reload, onFinished = { startupFinished = true })
    }
    if (aboutOpen) BexInfoDialog(stringResource(R.string.sidebar_about), stringResource(R.string.sidebar_about_body),
        stringResource(R.string.close), onDismiss = { aboutOpen = false })
    deleteId?.let { id ->
        BexConfirm(
            title = stringResource(R.string.delete_session_title), message = stringResource(R.string.delete_session_body),
            confirm = stringResource(R.string.delete), cancel = stringResource(R.string.cancel),
            onConfirm = { runtime.delete(id); deleteId = null }, onDismiss = { deleteId = null },
        )
    }
}

internal fun failureText(failure: ChatFailure): Int = when (failure) {
    ChatFailure.IMAGE_INPUT_REJECTED -> R.string.error_image_input
    ChatFailure.CONFIGURATION -> R.string.error_configuration
    ChatFailure.CAPABILITY_CONFIGURATION -> R.string.error_capability_configuration
    ChatFailure.CAPABILITY_CONFLICT -> R.string.error_capability_conflict
    ChatFailure.TOOLS_UNAVAILABLE -> R.string.error_tools_unavailable
    ChatFailure.AUTHENTICATION -> R.string.error_authentication
    ChatFailure.RATE_LIMIT -> R.string.error_rate_limit
    ChatFailure.CONTEXT_LIMIT -> R.string.error_context
    ChatFailure.REQUEST_REJECTED -> R.string.error_request_rejected
    ChatFailure.WEB_UNAVAILABLE -> R.string.error_web_unavailable
    ChatFailure.NETWORK -> R.string.error_network
    ChatFailure.RESPONSE_TIMEOUT -> R.string.error_response_timeout
    ChatFailure.RESPONSE -> R.string.error_response
    ChatFailure.PROTOCOL_OUTPUT -> R.string.error_protocol_output
    ChatFailure.STORAGE -> R.string.error_storage
}
