package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.agentlab.bex.layer05_common.model.*
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.R

/** 对话页只组装界面；草稿内容在输入区内部读取，页面只响应已发送的消息。 */
@Composable
fun ChatScreen(
    snapshot: ChatSnapshot,
    onSend: (String) -> Unit,
    onNew: () -> Unit,
    onOpenDrawer: () -> Unit,
    onRetry: () -> Unit,
    onModel: (String, String) -> Unit,
    onThinking: (ThinkingEffort) -> Unit,
    interactive: Boolean = true,
    onOpenWebPage: (String) -> Boolean,
) {
    val messages = snapshot.active?.messages.orEmpty()
    val conversationId = snapshot.activeId.orEmpty()
    val drafts = remember { mutableMapOf<String, TextFieldState>() }
    val positions = remember { mutableMapOf<String, LazyListState>() }
    val inputState = remember(conversationId) { drafts.getOrPut(conversationId) { TextFieldState() } }
    val listState = remember(conversationId) {
        positions.getOrPut(conversationId) { LazyListState(firstVisibleItemIndex = messages.lastIndex.coerceAtLeast(0)) }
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
                Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            // 在布局阶段合并系统导航栏和键盘边距，不额外启动一套高度动画。
                            .windowInsetsPadding(if (interactive) WindowInsets.navigationBars.union(WindowInsets.ime) else WindowInsets.navigationBars),
                    ) {
                        if (messages.isEmpty()) {
                            Spacer(modifier = Modifier.weight(1f))
                        } else {
                            ChatMessages(
                                onOpenWebPage = onOpenWebPage,
                                interactive = interactive,
                                messages = messages,
                                conversationId = conversationId,
                                listState = listState,
                                modifier = Modifier
                                    .weight(1f)
                                    .align(Alignment.CenterHorizontally)
                                    .widthIn(max = BexStyle.contentMax)
                                    .fillMaxWidth(),
                            )
                        }
                        if (interactive && snapshot.busyId == snapshot.activeId && snapshot.busyId != null) {
                            BexBusy(modifier = Modifier.align(Alignment.CenterHorizontally).padding(BexStyle.sm))
                        }
                        if (snapshot.failure != null && (snapshot.failedId == null || snapshot.failedId == snapshot.activeId)) {
                            BexText(
                                stringResource(com.agentlab.bex.layer02_ui.failureText(snapshot.failure)),
                                color = BexTheme.colors.error,
                                modifier = Modifier.padding(horizontal = BexStyle.xl, vertical = BexStyle.sm),
                            )
                        }
                        if (waitingForReply && snapshot.busyId == null) {
                            BexButton(onClick = onRetry) { BexText(stringResource(R.string.chat_retry)) }
                        }
                        ChatInput(
                            inputState = inputState,
                            menuState = menuState,
                            interactive = interactive,
                            focusRequester = inputFocus,
                            onSend = onSend,
                            sendingEnabled = snapshot.ready && !snapshot.savingSettings && snapshot.busyId == null && !waitingForReply && snapshot.settings.apiKey.isNotBlank(),
                            settings = snapshot.settings,
                            selectionEnabled = !snapshot.savingSettings,
                            onModel = onModel,
                            onThinking = onThinking,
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

/** 消息列表只接收发送后的内容，不订阅草稿、光标或输入焦点。 */
@Composable
private fun ChatMessages(messages: List<ChatMessage>, conversationId: String,
    listState: LazyListState, modifier: Modifier = Modifier, onOpenWebPage: (String) -> Boolean, interactive: Boolean) {
    var previousSize by remember(conversationId) { mutableIntStateOf(messages.size) }
    LaunchedEffect(conversationId, messages.size) {
        if (messages.size > previousSize) {
            // 只在新增消息时定位，避免滚动动画与系统键盘动画互相争抢。
            listState.scrollToItem(messages.lastIndex)
        }
        previousSize = messages.size
    }
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = BexStyle.xl, vertical = BexStyle.lg),
        verticalArrangement = Arrangement.spacedBy(BexStyle.md),
    ) {
        itemsIndexed(
            items = messages,
            key = { _, message -> message.id },
            contentType = { _, message -> message.role },
        ) { _, message ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(
                    start = if (message.role == ChatRole.USER) BexStyle.indent else BexStyle.none,
                    end = if (message.role == ChatRole.USER) BexStyle.none else BexStyle.indent,
                ),
                horizontalArrangement = if (message.role == ChatRole.USER) Arrangement.End else Arrangement.Start,
            ) {
                BexPanel(
                    shape = BexShapes.panel,
                    color = BexTheme.colors.selected,
                ) {
                    Column(Modifier.widthIn(max = BexStyle.messageMax).padding(horizontal = BexStyle.lg, vertical = BexStyle.md),
                        verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                        SelectionContainer { BexText(message.text, style = BexTheme.body) }
                        if (message.webEvidence.isNotEmpty()) WebSources(message.webEvidence, onOpenWebPage, active = interactive)
                    }
                }
            }
        }
    }
}
