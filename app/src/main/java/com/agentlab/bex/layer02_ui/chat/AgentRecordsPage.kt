package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer01_execution.ExecutionRuntime
import com.agentlab.bex.layer02_ui.components.*
import kotlinx.coroutines.CancellationException
import org.json.JSONObject

/** 只通过执行层加载记录；隐藏页面停止订阅，任务与记忆分别展示。 */
@Composable
internal fun AgentRecordsPage(
    runtime: ExecutionRuntime,
    conversation: String,
    active: Boolean,
    onBack: () -> Unit,
) {
    var memories by rememberSaveable { mutableStateOf(false) }
    var records by remember {
        mutableStateOf<Pair<Map<String, String>, Map<String, String>>>(
            emptyMap<String, String>() to emptyMap()
        )
    }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(active, conversation) {
        if (active) {
            suspend fun refresh() {
                try {
                    records = runtime.loadAgentRecords(conversation)
                    failed = false
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed = true
                }
            }
            refresh()
            runtime.agentRecordChanges().collect { if (it == "tasks" || it == "memory") refresh() }
        }
    }
    BexPanel(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            BexHeader(
                title = stringResource(R.string.agent_records),
                leading = {
                    BexButton(onBack) {
                        BexIcon(R.drawable.ic_chevron_left, stringResource(R.string.close))
                    }
                },
            )
            Row(Modifier.fillMaxWidth()) {
                BexButton({ memories = false }, Modifier.weight(1f), selected = !memories) {
                    BexText(stringResource(R.string.agent_tasks))
                }
                BexButton({ memories = true }, Modifier.weight(1f), selected = memories) {
                    BexText(stringResource(R.string.agent_memory))
                }
            }
            val rows = if (memories) records.second else records.first
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(BexStyle.lg),
                verticalArrangement = Arrangement.spacedBy(BexStyle.md),
            ) {
                if (failed)
                    item {
                        BexText(
                            stringResource(R.string.agent_records_error),
                            color = BexTheme.colors.error,
                        )
                    }
                if (rows.isEmpty())
                    item {
                        BexText(
                            stringResource(R.string.agent_records_empty),
                            color = BexTheme.colors.muted,
                        )
                    }
                items(
                    rows.entries.toList(),
                    key = { it.key },
                    contentType = { if (memories) "memory" else "task" },
                ) { entry ->
                    var expanded by rememberSaveable(entry.key) { mutableStateOf(false) }
                    val task =
                        if (memories) null else remember(entry.value) { JSONObject(entry.value) }
                    val title =
                        if (memories) entry.value.take(80)
                        else task!!.optString("question").take(80)
                    Column(verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                        ProcessHeader(title, false, expanded, active, { expanded = !expanded })
                        if (task != null)
                            BexText(
                                task.optString("status"),
                                style = BexTheme.caption,
                                color = BexTheme.colors.muted,
                            )
                        if (expanded) {
                            val body =
                                if (memories) entry.value
                                else
                                    listOf(
                                            task!!.optString("question"),
                                            task.optString("result"),
                                            task.optString("note"),
                                            task.optString("error_type"),
                                            task.optJSONArray("result_files")?.toString().orEmpty(),
                                        )
                                        .filter { it.isNotBlank() }
                                        .joinToString("\n\n")
                            body.chunked(8192).forEach {
                                SelectionContainer { BexText(it, style = BexTheme.caption) }
                            }
                            if (memories)
                                BexButton(
                                    { runtime.deleteSavedMemory(entry.key) },
                                    enabled = active,
                                ) {
                                    BexText(
                                        stringResource(R.string.delete),
                                        color = BexTheme.colors.error,
                                    )
                                }
                            else if (task!!.optString("status") in setOf("QUEUED", "RUNNING"))
                                BexButton(
                                    { runtime.cancelSavedTask(conversation, entry.key) },
                                    enabled = active,
                                ) {
                                    BexText(stringResource(R.string.cancel))
                                }
                            else
                                BexButton(
                                    { runtime.deleteSavedTask(conversation, entry.key) },
                                    enabled = active,
                                ) {
                                    BexText(
                                        stringResource(R.string.delete_task_record),
                                        color = BexTheme.colors.error,
                                    )
                                }
                        }
                    }
                }
            }
        }
    }
}
