package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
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

private data class ContextRow(val key: String, val heading: String, val body: String)

/** 详情页独立保存两个标签页的滚动位置，长上下文在后台拆分后惰性显示。 */
@Composable
internal fun ConversationDetails(chat: Conversation, settings: AiSettings, live: StateFlow<ChatLiveSnapshot>, onBack: () -> Unit) {
    var logsTab by rememberSaveable(chat.id) { mutableStateOf(false) }
    val contextScroll = rememberLazyListState()
    val logScroll = rememberLazyListState()
    val entries by produceState(ExecutionLog.entries.value, logsTab) {
        if (logsTab) ExecutionLog.entries.collect { value = it }
    }
    val pending by produceState(live.value, live, logsTab) {
        if (!logsTab) live.collect { value = it }
    }
    val messages = remember(chat.messages, pending.message) { chat.messages + listOfNotNull(pending.message?.takeIf { next -> chat.messages.none { it.id == next.id } }) }
    val rows by produceState<List<ContextRow>>(emptyList(), messages, settings, logsTab) {
        if (!logsTab) value = withContext(Dispatchers.Default) {
            val secrets = (settings.profiles.map { it.apiKey } + settings.webSearch.sources.map { it.apiKey } +
                settings.capabilities.flatMap { config -> runCatching { JSONObject(config.headers).let { json ->
                    json.keys().asSequence().map { json.optString(it) }.toList() } }.getOrDefault(emptyList()) })
                .filter { it.isNotBlank() }.sortedByDescending { it.length }
            buildList {
                fun append(id: String, heading: String, text: String) {
                    if (text.isEmpty()) return
                    var safe = text
                    secrets.forEach { safe = safe.replace(it, "[redacted]") }
                    safe.chunked(8192).forEachIndexed { index, part -> add(ContextRow("$id:$index", heading, part)) }
                }
                messages.forEach { message ->
                    message.systemPrompt.forEachIndexed { index, prompt -> append("${message.id}:system:$index", "SYSTEM", prompt) }
                    message.toolExchanges.forEachIndexed { index, exchange ->
                        append("${message.id}:exchange:$index", "ASSISTANT", exchange.assistantText)
                        append("${message.id}:exchange:$index:thinking", "THINKING", exchange.reasoning.orEmpty())
                        exchange.calls.forEach { append("${message.id}:call:${it.id}", "${it.name} · ${it.id}", it.arguments) }
                        exchange.results.forEach { append("${message.id}:result:${it.callId}", "TOOL · ${it.callId}", it.content) }
                    }
                    append("${message.id}:reasoning", "THINKING", message.reasoningText.orEmpty())
                    append(message.id, "${message.role} · ${message.model.orEmpty()}", message.contextText())
                }
            }
        }
    }
    BexPanel(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            BexHeader(title = stringResource(R.string.conversation_details), leading = {
                BexButton(onBack) { BexIcon(R.drawable.ic_chevron_left, stringResource(R.string.close)) }
            })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                BexButton({ logsTab = false }, selected = !logsTab) { BexText(stringResource(R.string.details_conversation)) }
                BexButton({ logsTab = true }, selected = logsTab) { BexText(stringResource(R.string.details_logs)) }
            }
            if (logsTab) {
                val filtered = remember(entries, chat.id) { entries.filter { it.conversationId == chat.id || it.conversationId == null } }
                LazyColumn(state = logScroll, contentPadding = PaddingValues(BexStyle.lg), verticalArrangement = Arrangement.spacedBy(BexStyle.md)) {
                    if (filtered.isEmpty()) item { BexText(stringResource(R.string.details_empty_logs)) }
                    items(filtered, key = { it.id }) { entry ->
                        val time = remember(entry.time) { SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.getDefault()).format(Date(entry.time)) }
                        SelectionContainer { Column {
                            BexText("$time · ${entry.stage} · ${entry.outcome}", style = BexTheme.caption,
                                color = if (entry.outcome.contains("FAILED")) BexTheme.colors.error else BexTheme.colors.text)
                            entry.turnId?.let { BexText(it, style = BexTheme.caption, color = BexTheme.colors.muted) }
                            if (entry.location.isNotBlank()) BexText(entry.location, style = BexTheme.caption)
                        } }
                    }
                }
            } else LazyColumn(state = contextScroll, contentPadding = PaddingValues(BexStyle.lg), verticalArrangement = Arrangement.spacedBy(BexStyle.md)) {
                item(key = "help") { BexText(stringResource(R.string.details_context_help), style = BexTheme.caption) }
                items(rows, key = { it.key }) { row -> SelectionContainer { Column {
                    BexText(row.heading, style = BexTheme.caption, color = BexTheme.colors.muted)
                    BexText(row.body)
                } } }
            }
        }
    }
}
