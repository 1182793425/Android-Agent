package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.*

/** 完整回答的操作插槽，后续操作共享同一行与按钮风格。 */
@Suppress("DEPRECATION")
@Composable
internal fun ReplyActions(message: ChatMessage, interactive: Boolean, extra: @Composable RowScope.() -> Unit = {}) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(message.id) { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(BexStyle.xs)) {
        BexButton({ clipboard.setText(AnnotatedString(message.replyText())); copied = true }, enabled = interactive) {
            BexIcon(if (copied) R.drawable.ic_check else R.drawable.ic_copy,
                stringResource(if (copied) R.string.markdown_copied else R.string.markdown_copy))
        }
        extra()
    }
}

/** 总过程在固定列表项内展开，不卸载正文解析器，也不对整页启动位移动画。 */
@Composable
internal fun CompletedProcess(message: ChatMessage, expanded: Boolean, interactive: Boolean, toggle: () -> Unit) {
    val motion = BexMotion.control
    Column(Modifier.fillMaxWidth()) {
        ProcessHeader(message.durationMs?.let { stringResource(R.string.process_duration, it / 60000, it / 1000 % 60) }
            ?: stringResource(R.string.process_history), false, expanded, interactive, toggle)
        AnimatedVisibility(expanded, enter = expandVertically(motion.spec(true)), exit = shrinkVertically(motion.spec(false))) {
            Column(Modifier.fillMaxWidth().heightIn(max = BexStyle.menuMax).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                message.trace.filterNot { it.finalAnswer }.forEach { node -> key(node.id) {
                    var open by remember { mutableStateOf(false) }
                    if (node.kind == TraceKind.TOOL) {
                        val status = message.toolExecutions.firstOrNull { it.callId == node.callId }
                        ToolProcessHeader(status, open, interactive, false, { open = !open })
                    } else ProcessHeader(stringResource(if (node.kind == TraceKind.THINKING) R.string.process_thought else R.string.details_reply),
                        false, open, interactive, { open = !open })
                    AnimatedVisibility(open, enter = expandVertically(motion.spec(true)), exit = shrinkVertically(motion.spec(false))) {
                        SelectionContainer { BexText(node.text, style = BexTheme.caption) }
                    }
                } }
                if (message.trace.isEmpty()) {
                    SelectionContainer { BexText(message.reasoningText.orEmpty().ifBlank { stringResource(R.string.process_details_unavailable) }, style = BexTheme.caption) }
                    message.toolExecutions.forEach { ToolProcessMetrics(it) }
                }
            }
        }
    }
}

@Composable
internal fun ConversationHeading(title: String, interactive: Boolean, onDetails: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
        BexText(title.ifBlank { stringResource(R.string.chat_new_conversation) },
            Modifier.weight(1f, fill = false).widthIn(max = BexStyle.messageMax), style = BexTheme.heading,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        BexButton(onDetails, enabled = interactive) { BexIcon(R.drawable.ic_info, stringResource(R.string.conversation_details)) }
    }
}
