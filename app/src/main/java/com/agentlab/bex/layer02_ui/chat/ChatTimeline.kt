package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.chat.markdown.ChatMarkdown
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.flow.StateFlow

/** 高频流式状态只在消息区域订阅，消息 ID 和 Markdown 块身份不随分片改变。 */
@Composable
internal fun ChatTimeline(messages: List<ChatMessage>, conversationId: String, busy: Boolean,
    liveState: StateFlow<ChatLiveSnapshot>, listState: LazyListState, modifier: Modifier,
    onOpenWebPage: (String) -> Boolean, interactive: Boolean) {
    val live by liveState.collectAsState()
    val execution = live.executionStatus?.takeIf { it.conversationId == conversationId }
    val pending = execution?.takeIf { messages.lastOrNull()?.id != it.messageId }?.let {
        live.message ?: ChatMessage(id = it.messageId, role = ChatRole.ASSISTANT, text = "")
    }
    var previousSize by remember(conversationId) { mutableIntStateOf(messages.size) }
    var followTail by remember(conversationId) { mutableStateOf(!listState.canScrollForward) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }.collect { moving ->
            if (!moving) followTail = !listState.canScrollForward
        }
    }
    LaunchedEffect(conversationId, messages.size) {
        if (messages.size > previousSize) {
            followTail = true
            listState.scrollToItem(messages.lastIndex)
        }
        previousSize = messages.size
    }
    LaunchedEffect(listState, busy, interactive) {
        if (busy && interactive) snapshotFlow {
            val info = listState.layoutInfo
            val tail = info.visibleItemsInfo.lastOrNull()
            Triple(info.totalItemsCount, tail?.offset, tail?.size)
        }.collect {
            // 观察真实排版增长，后台 Markdown 完成排版后也能跟随；用户上翻期间不抢滚动。
            if (followTail && !listState.isScrollInProgress) listState.scrollBy(Float.MAX_VALUE)
        }
    }
    LazyColumn(state = listState, modifier = modifier,
        contentPadding = PaddingValues(horizontal = BexStyle.xl, vertical = BexStyle.lg),
        verticalArrangement = Arrangement.spacedBy(BexStyle.md)) {
        items(messages, key = { it.id }, contentType = { it.role }) { message ->
            if (message.role == ChatRole.USER) {
                Row(Modifier.fillMaxWidth().padding(start = BexStyle.indent), horizontalArrangement = Arrangement.End) {
                    BexPanel(shape = BexShapes.panel, color = BexTheme.colors.selected) {
                        SelectionContainer {
                            BexText(message.text, Modifier.widthIn(max = BexStyle.messageMax)
                                .padding(horizontal = BexStyle.lg, vertical = BexStyle.md))
                        }
                    }
                }
            } else AssistantAnswer(message, null, false, onOpenWebPage, interactive)
        }
        if (pending != null) item(key = pending.id, contentType = ChatRole.ASSISTANT) {
            AssistantAnswer(pending, execution, busy, onOpenWebPage, interactive)
        }
    }
}

/** AI 回答直接铺在页面背景上，仅代码块和用户消息使用局部底色。 */
@Composable
private fun AssistantAnswer(message: ChatMessage, execution: ConversationExecutionStatus?, streaming: Boolean,
    onOpenWebPage: (String) -> Boolean, interactive: Boolean) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
        if (execution != null) ConversationActivity(execution.phase)
        ToolActivity(execution?.tools ?: message.toolExecutions, live = streaming, interactive = interactive)
        if (!message.reasoningText.isNullOrEmpty()) {
            var expanded by remember(message.id) { mutableStateOf(false) }
            BexToolButton({ expanded = !expanded }, stringResource(R.string.thinking_title), compact = true, enabled = interactive) {
                BexText(stringResource(R.string.thinking_title), style = BexTheme.caption, color = BexTheme.colors.muted)
                Spacer(Modifier.width(BexStyle.xs))
                BexAnimatedMenuIcon(BexMenuIconKind.CHEVRON, expanded)
            }
            if (expanded) ChatMarkdown(message.id + ":thinking", message.reasoningText, streaming, onOpenWebPage, interactive)
        }
        if (message.text.isNotEmpty()) ChatMarkdown(message.id, message.text, streaming, onOpenWebPage, interactive, Modifier.fillMaxWidth())
        if (message.webEvidence.isNotEmpty()) WebSources(message.webEvidence, onOpenWebPage, active = interactive)
    }
}
