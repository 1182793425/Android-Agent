package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class ContextRow(val key: String, val heading: String, val body: String, val technical: Boolean)

/** 上下文按消息顺序展示，技术内容按需展开；两个标签独立保留滚动位置。 */
@Suppress("DEPRECATION")
@Composable
internal fun ConversationDetails(chat: Conversation, settings: AiSettings, live: StateFlow<ChatLiveSnapshot>, onBack: () -> Unit) {
    var logsTab by rememberSaveable(chat.id) { mutableStateOf(false) }
    var copied by remember(chat.id) { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    val contextScroll = rememberLazyListState()
    val logScroll = rememberLazyListState()
    val entries by produceState(ExecutionLog.entries.value, logsTab) {
        if (logsTab) ExecutionLog.entries.collect { value = it }
    }
    val pending by produceState(live.value, live, logsTab) {
        if (!logsTab) live.collect { value = it }
    }
    val messages = remember(chat.messages, pending.message) { chat.messages + listOfNotNull(pending.message?.takeIf { next -> chat.messages.none { it.id == next.id } }) }
    val labels = listOf(R.string.details_user, R.string.details_assistant, R.string.details_system,
        R.string.process_thought, R.string.details_tool_arguments, R.string.details_tool_result, R.string.details_web_evidence, R.string.details_context_view, R.string.details_context_projection, R.string.details_approval).map { stringResource(it) }
    // 批准结论使用用户语言展示，操作名只在映射缺失时回退。
    val approvalOutcomes = buildMap { ApprovalOutcome.entries.forEach { put(it, approvalOutcomeText(it)) } }
    val approvalIntents = buildMap {
        chat.messages.forEach { message -> message.approvals.forEach { record ->
            if (record.operation !in this) put(record.operation, confirmationIntent(record.operation))
        } }
    }
    val rows by produceState<List<ContextRow>>(emptyList(), messages, settings, logsTab, labels, approvalOutcomes, approvalIntents) {
        if (!logsTab) value = withContext(Dispatchers.Default) {
            val prompts = mutableSetOf<String>()
            buildList {
                fun append(id: String, heading: String, text: String, technical: Boolean = true) {
                    if (text.isBlank()) return
                    val redacted = com.agentlab.bex.layer04_agent_tools.ToolInvocationPreview.sanitize(text, settings, limit = text.length)
                    val safe = if (technical) runCatching { JSONObject(redacted).toString(2) }.getOrDefault(redacted) else redacted
                    // 完整脱敏后再分块，避免凭据跨分块边界时漏出。
                    safe.chunked(8192).forEachIndexed { index, part ->
                        add(ContextRow("$id:$index", heading, part.replace(chat.id, "[conversation]"), technical))
                    }
                }
                messages.asReversed().forEachIndexed { number, message ->
                    val sentAt = if (message.createdAt > 0) java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z").format(java.time.Instant.ofEpochMilli(message.createdAt).atZone(java.time.ZoneId.systemDefault())) else ""
                    if(message.contextReplacements > 0) append(message.id + ":projection-note", labels[7], labels[8], false)
                    val heading = "$sentAt · ${number + 1} · ${if (message.role == ChatRole.USER) labels[0] else if (message.role == ChatRole.SYSTEM) labels[2] else labels[1]}"
                    message.systemPrompt.forEachIndexed { index, prompt ->
                        if (prompts.add(prompt)) append("${message.id}:system:$index", labels[2], prompt)
                    }
                    message.toolExchanges.forEachIndexed { index, exchange ->
                        append("${message.id}:exchange:$index", "$heading · ${index + 1}", exchange.assistantText, false)
                        append("${message.id}:exchange:$index:thinking", labels[3], exchange.reasoning.orEmpty())
                        exchange.calls.forEach { call ->
                            append("${message.id}:call:${call.id}", "${call.name} · ${labels[4]}", call.arguments)
                            exchange.results.firstOrNull { it.callId == call.id }?.let {
                                append("${message.id}:result:${it.callId}", "${call.name} · ${labels[5]}", it.content)
                            }
                        }
                    }
                    append("${message.id}:reasoning", labels[3], message.reasoningText.orEmpty())
                    append(message.id, heading + message.model?.let { " · $it" }.orEmpty(), message.text, false)
                    message.webEvidence.forEachIndexed { index, evidence ->
                        append("${message.id}:web:$index", "${labels[6]} · ${evidence.tool}", evidence.result)
                    }
                    message.approvals.forEachIndexed { index, record ->
                        val outcome = approvalOutcomes[record.outcome] ?: record.outcome.name
                        val intent = approvalIntents[record.operation] ?: record.operation
                        append("${message.id}:approval:$index", "${labels[9]} · $intent",
                            listOf(outcome, record.detail).filter { it.isNotBlank() }.joinToString(" · "), false)
                    }
                }
            }
        }
    }
    BexPanel(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            BexHeader(title = stringResource(R.string.conversation_details), leading = {
                BexButton(onBack) { BexIcon(R.drawable.ic_chevron_left, stringResource(R.string.close)) }
            })
            Row(Modifier.fillMaxWidth()) {
                BexButton({ logsTab = false }, Modifier.weight(1f), selected = !logsTab) { BexText(stringResource(R.string.details_conversation)) }
                BexButton({ logsTab = true }, Modifier.weight(1f), selected = logsTab) { BexText(stringResource(R.string.details_logs)) }
            }
            BexButton({ clipboard.setText(AnnotatedString(chat.id)); copied = true }, Modifier.fillMaxWidth()) {
                BexText(stringResource(if (copied) R.string.details_id_copied else R.string.details_id, chat.id),
                    Modifier.weight(1f), style = BexTheme.caption, color = BexTheme.colors.muted,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                BexIcon(if (copied) R.drawable.ic_check else R.drawable.ic_copy, stringResource(R.string.markdown_copy))
            }
            if (logsTab) {
                val filtered = remember(entries, chat.id) { entries.filter { it.conversationId == chat.id } }
                val turns = remember(filtered) { filtered.mapNotNull { it.turnId }.distinct().withIndex().associate { it.value to it.index + 1 } }
                LazyColumn(Modifier.weight(1f), state = logScroll, contentPadding = PaddingValues(BexStyle.lg), verticalArrangement = Arrangement.spacedBy(BexStyle.md)) {
                    if (filtered.isEmpty()) item { BexText(stringResource(R.string.details_empty_logs)) }
                    items(filtered.asReversed(), key = { it.id }, contentType = { "log" }) { entry ->
                        val time = remember(entry.time) { SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.getDefault()).format(Date(entry.time)) }
                        val stage = stringResource(when (entry.stage.substringBefore(':')) {
                            "model" -> R.string.details_stage_model
                            "tool" -> R.string.details_stage_tool
                            "release", "resource-release" -> R.string.details_stage_cleanup
                            "timeout" -> R.string.tool_timeout
                            "persistence" -> R.string.details_stage_save
                            "turn" -> R.string.details_stage_turn
                            "confirmation" -> R.string.details_stage_confirmation
                            "approval-review" -> R.string.details_stage_review
                            else -> R.string.details_stage_event
                        })
                        val failed = entry.outcome.contains("FAILED") || entry.outcome.contains("TIMED_OUT")
                        val status = stringResource(when (entry.outcome.substringBefore(':')) {
                            "STARTED", "STARTING", "RUNNING" -> R.string.process_running
                            "COMPLETED", "SUCCEEDED" -> R.string.tool_succeeded
                            "FAILED" -> R.string.tool_failed
                            "CANCELLED" -> R.string.tool_cancelled
                            "TIMED_OUT" -> R.string.tool_timeout
                            "CACHED" -> R.string.details_cached
                            "WAITING_USER" -> R.string.confirm_waiting
                            "APPROVED" -> R.string.confirm_approved
                            "APPROVED_GRANTED" -> R.string.approval_outcome_approved_granted
                            "GRANTED" -> R.string.approval_outcome_granted
                            "USER_DECLINED" -> R.string.confirm_declined
                            "AUTO_DECLINED" -> R.string.approval_outcome_auto_declined
                            "allow" -> R.string.approval_outcome_review_allowed
                            "deny" -> R.string.approval_outcome_review_denied
                            "ask" -> R.string.approval_outcome_review_ask
                            else -> R.string.details_stage_event
                        })
                        val turn = entry.turnId?.let { turns[it] }?.let { stringResource(R.string.details_turn_number, it) }.orEmpty()
                        val operation = if (entry.stage.startsWith("tool:")) entry.stage.substringAfterLast(':') else ""
                        var expanded by rememberSaveable(entry.id) { mutableStateOf(false) }
                        Column(verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                            BexText("$time · $turn", style = BexTheme.caption, color = BexTheme.colors.muted)
                            ProcessHeader(listOf(stage, operation, status).filter { it.isNotBlank() }.joinToString(" · "),
                                false, expanded, true, { expanded = !expanded })
                            if (failed) BexText(entry.outcome.substringAfter(':', entry.outcome), style = BexTheme.caption, color = BexTheme.colors.error)
                            if (expanded) SelectionContainer {
                                BexText(listOf(entry.stage, entry.outcome, entry.location).filter { it.isNotBlank() }
                                    .joinToString("\n").replace(chat.id, "[conversation]"), style = BexTheme.caption)
                            }
                        }
                    }
                }
            } else LazyColumn(Modifier.weight(1f), state = contextScroll, contentPadding = PaddingValues(BexStyle.lg), verticalArrangement = Arrangement.spacedBy(BexStyle.md)) {
                item(key = "help") { BexText(stringResource(R.string.details_context_help), style = BexTheme.caption, color = BexTheme.colors.muted) }
                items(rows, key = { it.key }, contentType = { if (it.technical) "technical" else "message" }) { row ->
                    var expanded by rememberSaveable(row.key) { mutableStateOf(false) }
                    Column(verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                        if (row.technical) ProcessHeader(row.heading, false, expanded, true, { expanded = !expanded })
                        else BexText(row.heading, style = BexTheme.caption, color = BexTheme.colors.muted)
                        if (!row.technical || expanded) SelectionContainer { BexText(row.body, style = if (row.technical) BexTheme.caption else BexTheme.body) }
                    }
                }
            }
        }
    }
}

/** 批准结论只保留可核对的一句话，不展示工具参数原文。 */
@Composable
private fun approvalOutcomeText(outcome: ApprovalOutcome): String = stringResource(when (outcome) {
    ApprovalOutcome.APPROVED -> R.string.approval_outcome_approved
    ApprovalOutcome.DECLINED -> R.string.approval_outcome_declined
    ApprovalOutcome.AUTO_DECLINED -> R.string.approval_outcome_auto_declined
    ApprovalOutcome.GRANTED -> R.string.approval_outcome_granted
    ApprovalOutcome.REVIEW_ALLOWED -> R.string.approval_outcome_review_allowed
    ApprovalOutcome.REVIEW_DENIED -> R.string.approval_outcome_review_denied
})
