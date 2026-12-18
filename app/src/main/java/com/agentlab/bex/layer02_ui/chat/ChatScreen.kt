package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import com.agentlab.bex.layer06_common.model.*
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.R
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.StateFlow

/** 对话页只组装界面；草稿内容在输入区内部读取，页面只响应已发送的消息。 */
@OptIn(kotlinx.coroutines.FlowPreview::class)
@Composable
fun ChatScreen(
    snapshot: ChatSnapshot,
    liveState: StateFlow<ChatLiveSnapshot>,
    onSend: (String) -> Unit,
    onNew: () -> Unit,
    onOpenDrawer: () -> Unit,
    onRetry: () -> Unit,
    onModel: (String, String) -> Unit,
    onThinking: (ThinkingEffort) -> Unit,
    onVoiceInput: () -> Unit,
    onPickFile: () -> Unit, onPickFolder: () -> Unit, onRemoveAttachment: (String, String) -> Unit,
    onApprovalMode: (ApprovalMode) -> Unit, onReviewer: (String) -> Unit,
    onWebSearch: (Boolean) -> Unit,
    onStop: () -> Unit,
    onResolveConfirmation: (String, ConfirmationResolution) -> Unit,
    onDetails: () -> Unit,
    onSources: (ChatMessage) -> Unit,
    interactive: Boolean = true,
    onOpenWebPage: (String) -> Boolean,
    onDraftChange: (String, String) -> Unit, loadDraft: suspend (String) -> String,
) {
    val messages = snapshot.active?.messages.orEmpty()
    val conversationId = snapshot.activeId.orEmpty()
    val drafts = remember { mutableMapOf<String, TextFieldState>() }
    val positions = remember { mutableMapOf<String, LazyListState>() }
    val retainedIds = remember(snapshot.conversations) { snapshot.conversations.map { it.id }.toSet() }
    LaunchedEffect(retainedIds) {
        // 删除会话时一并释放输入与滚动缓存，不随长期使用无限累积。
        drafts.keys.retainAll(retainedIds)
        positions.keys.retainAll(retainedIds)
    }
    val inputState = remember(conversationId) { drafts.getOrPut(conversationId) { TextFieldState() } }
    LaunchedEffect(conversationId, messages.isEmpty(), inputState) {
        val initial = inputState.text.toString()
        val restored = try { loadDraft(conversationId) } catch(e: kotlinx.coroutines.CancellationException) { throw e } catch(_: Exception) { "" }
        if(initial.isEmpty() && inputState.text.toString() == initial && restored.isNotEmpty()) inputState.edit { append(restored) }
        snapshotFlow { inputState.text.toString() }.debounce(500).collect { onDraftChange(conversationId, it) }
    }
    DisposableEffect(conversationId, inputState) { onDispose { onDraftChange(conversationId, inputState.text.toString()) } }
    val initialScrollToEnd = remember(conversationId) { conversationId !in positions }
    val listState = remember(conversationId) {
        positions.getOrPut(conversationId) { LazyListState() }
    }
    val menuState = remember { BexMenuState() }
    val inputFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val waitingForReply = messages.lastOrNull()?.role == ChatRole.USER

    BexPanel(
        modifier = Modifier.fillMaxSize(),
        color = BexTheme.colors.background,
    ) {
        Box(modifier = Modifier.fillMaxSize().pointerInput(menuState) {
            // 空白区域关闭菜单；子按钮消费的点击不在这里重复触发关闭。
            detectTapGestures(onTap = { menuState.dismiss() })
        }) {
            if (messages.isEmpty()) {
                // 相对完整页面居中，不受顶部栏和输入区高度影响。
                ChatWelcome(modifier = Modifier.matchParentSize())
            }
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .windowInsetsPadding(
                        WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                    ),
            ) {
                BexHeader(
                    center = { ConversationHeading(snapshot.active?.title.orEmpty(), interactive && messages.isNotEmpty(), onDetails) },
                    leading = {
                        BexButton(onClick = {
                            focusManager.clearFocus()
                            keyboard?.hide()
                            onOpenDrawer()
                        }) {
                            BexIcon(R.drawable.ic_sidebar, stringResource(R.string.open_sidebar))
                        }
                    },
                    trailing = {
                        BexButton(onClick = {
                            // 空白会话中的草稿也保留，不因重复点击“＋”被清空。
                            if (messages.isNotEmpty()) {
                                onNew()
                                focusManager.clearFocus()
                                keyboard?.hide()
                            }
                        }, enabled = snapshot.ready) {
                            BexIcon(R.drawable.ic_add, stringResource(R.string.chat_new_conversation))
                        }
                    },
                )
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            // 在布局阶段合并系统导航栏和键盘边距，不额外启动一套高度动画。
                            .windowInsetsPadding(if (interactive) WindowInsets.navigationBars.union(WindowInsets.ime) else WindowInsets.navigationBars),
                    ) {
                        if (messages.isEmpty()) {
                            Spacer(modifier = Modifier.weight(1f))
                        } else {
                            ChatTimeline(
                                onSources = onSources,
                                onRetry = onRetry,
                                onOpenWebPage = onOpenWebPage,
                                interactive = interactive,
                                messages = messages,
                                liveState = liveState,
                                busy = snapshot.busyId == conversationId,
                                conversationId = conversationId,
                                listState = listState,
                                initialScrollToEnd = initialScrollToEnd,
                                modifier = Modifier
                                    .weight(1f)
                                    .align(Alignment.CenterHorizontally)
                                    .widthIn(max = BexStyle.contentMax)
                                    .fillMaxWidth(),
                            )
                        }
                        if (snapshot.failure != null && (snapshot.failedId == null || snapshot.failedId == snapshot.activeId)) {
                            BexText(
                                stringResource(com.agentlab.bex.layer02_ui.failureText(snapshot.failure)),
                                color = BexTheme.colors.error,
                                modifier = Modifier.padding(horizontal = BexStyle.xl, vertical = BexStyle.sm),
                            )
                        }
                        snapshot.attachments[conversationId].orEmpty().forEach { path ->
                            BexButton({ onRemoveAttachment(conversationId, path) }, enabled = interactive) {
                                BexIcon(R.drawable.ic_file, null)
                                BexText(path.substringAfterLast('/'), Modifier.weight(1f), style = BexTheme.caption, maxLines = 1)
                                BexIcon(R.drawable.ic_minus, stringResource(R.string.attachment_remove))
                            }
                        }
                        CacheUsageBar(messages, liveState, conversationId, Modifier.align(Alignment.CenterHorizontally)
                            .widthIn(max = BexStyle.contentMax).fillMaxWidth()
                            .padding(horizontal = BexStyle.lg))
                        val confirmation = snapshot.confirmations[conversationId]
                        if (confirmation != null) ActionConfirmationInput(confirmation, interactive, onResolveConfirmation,
                            Modifier.align(Alignment.CenterHorizontally).widthIn(max = BexStyle.contentMax)
                                .fillMaxWidth().padding(horizontal = BexStyle.lg, vertical = BexStyle.sm))
                        else ChatInput(
                            inputState = inputState,
                            menuState = menuState,
                            interactive = interactive,
                            focusRequester = inputFocus,
                            onSend = onSend,
                            onStop = onStop,
                            responding = snapshot.busyId != null && snapshot.busyId == snapshot.activeId,
                            sendingEnabled = snapshot.ready && !snapshot.savingSettings && snapshot.busyId == null && snapshot.settings.apiKey.isNotBlank(),
                            settings = snapshot.settings,
                            selectionEnabled = !snapshot.savingSettings,
                            onModel = onModel,
                            onThinking = onThinking,
                            onPickFile = onPickFile, onPickFolder = onPickFolder, onVoiceInput = onVoiceInput,
                            onApprovalMode = onApprovalMode, onReviewer = onReviewer,
                            approvalBusy = snapshot.pendingCapabilitySettings.any { it == "approval-mode" || it == "approval-reviewer" },
                            onWebSearch = onWebSearch,
                            webSearchBusy = CapabilitySettingKey.WEB_SEARCH in snapshot.pendingCapabilitySettings,
                            modifier = Modifier
                                .align(Alignment.CenterHorizontally)
                                .widthIn(max = BexStyle.contentMax)
                                .fillMaxWidth()
                                .padding(horizontal = BexStyle.lg, vertical = BexStyle.sm),
                        )
                    }
                }
            }
        }
    }
}

