package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.chat.markdown.rememberMarkdownDocument
import com.agentlab.bex.layer02_ui.chat.markdown.MarkdownSliceContent
import com.agentlab.bex.layer06_common.markdown.MarkdownRenderBlock
import com.agentlab.bex.layer06_common.markdown.MarkdownBlockKind
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.flow.StateFlow

private enum class TimelineRowKind { TIME, CONTEXT_NOTE, USER, SUMMARY, THINKING, TOOL, STATUS, DETAIL, BODY, HINT, ACTIONS }
private data class TimelineRow(val key: String, val kind: TimelineRowKind, val message: ChatMessage? = null,
    val block: MarkdownRenderBlock? = null, val messageId: String = message?.id.orEmpty(),
    val node: ConversationTraceNode? = null, val status: ToolExecutionStatus? = null,
    val phase: ConversationPhase? = null, val running: Boolean = false, val expansionKey: String = key)
/** 索引只保存分组边界，流式更新不复制整段历史的每一行。 */
private class TimelineRowGroups {
    private val groups = mutableListOf<List<TimelineRow>>()
    fun add(row: TimelineRow) { groups.add(listOf(row)) }
    fun addAll(rows: List<TimelineRow>) { if (rows.isNotEmpty()) groups.add(rows) }
    fun indexed(): List<TimelineRow> = TimelineRowIndex(groups.toList())
}
private class TimelineRowIndex(private val groups: List<List<TimelineRow>>) : AbstractList<TimelineRow>() {
    private val ends = IntArray(groups.size)
    override val size: Int
    init {
        var count = 0
        groups.forEachIndexed { index, group -> count += group.size; ends[index] = count }
        size = count
    }
    override fun get(index: Int): TimelineRow {
        if (index !in 0 until size) throw IndexOutOfBoundsException(index.toString())
        val found = ends.binarySearch(index + 1)
        val group = if (found >= 0) found else -found - 1
        val start = if (group == 0) 0 else ends[group - 1]
        return groups[group][index - start]
    }
}

private data class ParsedTimelineRows(val ready: Boolean, val rows: List<TimelineRow>)

@Composable
private fun rememberMarkdownRows(id: String, text: String, streaming: Boolean, messageId: String): ParsedTimelineRows {
    val document = rememberMarkdownDocument(id, text, streaming)
    val rows = remember(id, document) { document?.renderBlocks?.map { block ->
        TimelineRow(id + ":" + block.block.offset + ":" + block.part, TimelineRowKind.BODY,
            block = block, messageId = messageId)
    }.orEmpty() }
    return ParsedTimelineRows(text.isEmpty() || document?.source == text, rows)
}

private data class TailLayout(val following: Boolean, val responding: Boolean, val moving: Boolean, val lastIndex: Int, val overflow: Int?)

/** 高频流式状态只在消息区域订阅，消息 ID 和 Markdown 块身份不随分片改变。 */
@Composable
internal fun ChatTimeline(onSources: (ChatMessage) -> Unit, messages: List<ChatMessage>, conversationId: String, busy: Boolean,
    liveState: StateFlow<ChatLiveSnapshot>, listState: LazyListState, modifier: Modifier,
    onOpenWebPage: (String) -> Boolean, interactive: Boolean, initialScrollToEnd: Boolean, onRetry: () -> Unit) {
    val collectedLive by produceState(liveState.value.takeIf {
        it.executionStatus?.conversationId == conversationId
    } ?: ChatLiveSnapshot(), liveState, conversationId, interactive) {
        // 隐藏页面不消费分片；其他会话的输出也不驱动当前历史重组。
        if (interactive) liveState.collect { snapshot ->
            value = snapshot.takeIf { it.executionStatus?.conversationId == conversationId } ?: ChatLiveSnapshot()
        }
    }
    // 取消/终态由低频状态触发时直接读取最新值，避免隐藏期间冻结的草稿短暂回显。
    val latestLive = liveState.value
    val live = if (!busy || collectedLive.executionStatus?.messageId != latestLive.executionStatus?.messageId)
        latestLive else collectedLive
    // 两个 StateFlow 的 UI 订阅不保证同帧到达；过渡期间保留同会话临时节点。
    val retainedLive = remember(conversationId) { arrayOfNulls<ChatLiveSnapshot>(1) }
    val visibleLive = if (busy && live.executionStatus == null) retainedLive[0] ?: live else live
    SideEffect {
        if (live.executionStatus?.conversationId == conversationId) retainedLive[0] = live
        else if (!busy) retainedLive[0] = null
    }
    val execution = visibleLive.executionStatus?.takeIf { it.conversationId == conversationId }
    val pending = execution?.takeIf { messages.lastOrNull()?.id != it.messageId }?.let {
        visibleLive.message ?: ChatMessage(id = it.messageId, role = ChatRole.ASSISTANT, text = "")
    }
    val timeline = if (pending == null) messages else messages + pending
    val cacheTotals = remember(timeline) {
        var total = CacheUsage()
        buildMap<String, CacheUsage> {
            timeline.filter { it.role == ChatRole.ASSISTANT }.forEach {
                val usage = it.cacheUsage
                total += if (usage.reportedRequests + usage.missingRequests == 0)
                    CacheUsage(missingRequests = 1) else usage
                put(it.id, total)
            }
        }
    }
    val expanded = remember(conversationId) { mutableStateMapOf<String, Boolean>() }
    val detailReady = remember(conversationId) { mutableStateMapOf<String, Boolean>() }
    val tableScrolls = remember(conversationId) { mutableMapOf<String, ScrollState>() }
    var historyReady = true
    val rowGroups = TimelineRowGroups()
    with(rowGroups) {
        timeline.forEach { message -> key(message.id) {
                if(message.contextReplacements > 0) add(TimelineRow(message.id + ":context-note", TimelineRowKind.CONTEXT_NOTE, message))
                if (message.createdAt > 0) add(TimelineRow(message.id + ":time", TimelineRowKind.TIME, message))
                if (message.role == ChatRole.USER) add(TimelineRow(message.id, TimelineRowKind.USER, message))
                else {
                    val liveMessage = busy && pending?.id == message.id
                    val phase = execution?.takeIf { it.messageId == message.id }?.phase
                    val statuses = if (liveMessage) execution?.tools.orEmpty() else message.toolExecutions
                    val summaryKey = message.id + ":process"
                    val hasProcess = message.durationMs != null || message.trace.isNotEmpty() ||
                        !message.reasoningText.isNullOrEmpty() || statuses.isNotEmpty()
                    if (!liveMessage && hasProcess) add(TimelineRow(summaryKey, TimelineRowKind.SUMMARY, message))
                    if (liveMessage && message.trace.firstOrNull()?.kind != TraceKind.THINKING)
                        add(TimelineRow(summaryKey, TimelineRowKind.STATUS, messageId = message.id, phase = phase, running = true))
                    val showProcess = liveMessage
                    // 收起时只为最终正文建立组合节点，不进入隐藏过程的解析和状态分支。
                    val displayedTrace = remember(message.trace, showProcess) {
                        if (showProcess) message.trace else message.trace.filter { it.finalAnswer }
                    }
                    displayedTrace.forEachIndexed { index, node -> key(node.id) {
                        if (node.finalAnswer || showProcess) when (node.kind) {
                            TraceKind.TEXT -> {
                                val body = rememberMarkdownRows(node.id, node.text, liveMessage && index == message.trace.lastIndex, message.id)
                                if (!liveMessage && node.finalAnswer && !body.ready) historyReady = false
                                addAll(body.rows)
                            }
                            TraceKind.THINKING -> {
                                add(TimelineRow(node.id + ":thinking", TimelineRowKind.THINKING, messageId = message.id,
                                    node = node, running = liveMessage && index == message.trace.lastIndex && phase == ConversationPhase.THINKING,
                                    expansionKey = node.id))
                                if (expanded[node.id] == true) add(TimelineRow(node.id + ":detail", TimelineRowKind.DETAIL,
                                    messageId = message.id, node = node, expansionKey = node.id))
                            }
                            TraceKind.TOOL -> {
                                val status = statuses.firstOrNull { it.callId == node.callId }
                                add(TimelineRow(node.id + ":heading", TimelineRowKind.TOOL, messageId = message.id,
                                    node = node, status = status, running = liveMessage && status?.active == true, expansionKey = node.id))
                            }
                        }
                    } }
                    if (liveMessage && phase in setOf(ConversationPhase.WAITING_MODEL, ConversationPhase.PREPARING) && message.trace.isNotEmpty())
                        add(TimelineRow(message.id + ":waiting:" + message.trace.last().id, TimelineRowKind.STATUS,
                            messageId = message.id, phase = phase, running = true))
                    // 旧记录沿用已有思考和终态，不推断精确工具插入位置。
                    if (message.trace.isEmpty() || !liveMessage && message.trace.none { it.finalAnswer && it.kind == TraceKind.TEXT }) {
                        // 旧消息中的 reasoningText 仅保留在存储兼容层，不向界面展示。
                        if (showProcess) statuses.forEach { status ->
                            val id = message.id + ":legacy-tool:" + status.callId
                            add(TimelineRow(id, TimelineRowKind.TOOL, messageId = message.id, status = status,
                                running = liveMessage && status.active, expansionKey = id))
                            if (expanded[id] == true) add(TimelineRow(id + ":missing", TimelineRowKind.HINT, messageId = message.id, expansionKey = id))
                        }
                        val body = rememberMarkdownRows(message.id + ":answer", message.text, liveMessage, message.id)
                        if (!liveMessage && !body.ready) historyReady = false
                        addAll(body.rows)
                    } else if (!liveMessage && showProcess && message.trace.none { !it.finalAnswer })
                        add(TimelineRow(message.id + ":no-thinking", TimelineRowKind.HINT, messageId = message.id))
                }
                if (message.role == ChatRole.ASSISTANT && message.id != pending?.id)
                    add(TimelineRow(message.id + ":actions", TimelineRowKind.ACTIONS, message))
        } }
    }
    val rows = rowGroups.indexed()
    var initialPositioned by remember(conversationId, listState) { mutableStateOf(!initialScrollToEnd) }
    LaunchedEffect(conversationId, historyReady, rows.size) {
        if (!initialPositioned && historyReady && rows.isNotEmpty()) {
            listState.scrollToItem(rows.lastIndex)
            initialPositioned = true
        }
    }
    var previousLastId by remember(conversationId) { mutableStateOf(messages.lastOrNull()?.id) }
    var followTail by remember(conversationId, listState) { mutableStateOf(!listState.canScrollForward) }
    val userScroll = remember(conversationId, listState) {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                // 触摸或鼠标滚动立即交还控制权，程序补偿滚动不会关闭跟随。
                if (source == NestedScrollSource.UserInput && available.y != 0f) followTail = false
                return Offset.Zero
            }
        }
    }
    LaunchedEffect(conversationId, listState) {
        snapshotFlow { listState.isScrollInProgress to listState.canScrollForward }.collect { (moving, canForward) ->
            // 只有重新到达底部才恢复跟随，布局增长不能反过来关闭跟随。
            if (!moving && !canForward) followTail = true
        }
    }
    LaunchedEffect(conversationId, messages.lastOrNull()?.id) {
        val last = messages.lastOrNull()
        // 仅主动发送的新问题触发一次定位；回答落盘不能跳到长回答的开头。
        if (last != null && last.id != previousLastId && last.role == ChatRole.USER && interactive) {
            followTail = true
            val target = rows.indexOfFirst { it.messageId == last.id }
            if (target >= 0) listState.scrollToItem(target)
        }
        previousLastId = last?.id
    }
    val responding by rememberUpdatedState(busy && execution?.phase == ConversationPhase.RESPONDING)
    LaunchedEffect(conversationId, listState, interactive) {
        if (interactive) snapshotFlow {
            val info = listState.layoutInfo
            val tail = info.visibleItemsInfo.lastOrNull()
            val overflow = if (tail != null && tail.index == info.totalItemsCount - 1)
                (tail.offset + tail.size + info.afterContentPadding - info.viewportEndOffset).coerceAtLeast(0) else null
            TailLayout(followTail, responding,
                listState.isScrollInProgress, info.totalItemsCount - 1, overflow)
        }.collect { layout ->
            if (layout.following && !layout.moving && layout.lastIndex >= 0) {
                // 新尾项尚未进入视口时只定位该项；已可见时仅补偿实际溢出像素。
                if (layout.overflow == null) listState.scrollToItem(layout.lastIndex)
                else if (layout.overflow > 0) listState.scrollBy(layout.overflow.toFloat())
            }
        }
    }
    LaunchedEffect(messages.lastOrNull()?.id, historyReady, busy) {
        if (!busy && historyReady && messages.lastOrNull()?.role == ChatRole.ASSISTANT) {
            withFrameNanos { }; withFrameNanos { }
            if (followTail && interactive && rows.isNotEmpty()) listState.scrollToItem(rows.lastIndex)
        }
    }
    var historyInitialized by remember(conversationId) { mutableStateOf(false) }
    SideEffect { if (historyReady) historyInitialized = true }
    // 初次进入等待历史行索引；后续短回答解析不能卸载正在显示的列表。
    if (!historyReady && !historyInitialized) {
        Box(modifier)
        return
    }
    val rowMotion = BexMotion.control
    LazyColumn(state = listState, modifier = modifier.nestedScroll(userScroll),
        contentPadding = PaddingValues(horizontal = BexStyle.xl, vertical = BexStyle.lg),
        verticalArrangement = Arrangement.Top) {
        items(rows, key = { it.key }, contentType = {
            if (it.kind in setOf(TimelineRowKind.SUMMARY, TimelineRowKind.STATUS, TimelineRowKind.THINKING, TimelineRowKind.TOOL)) "process" else it.kind
        }) { row ->
            val message = row.message
            val toggle = {
                if (expanded[row.expansionKey] == true) {
                    expanded.remove(row.expansionKey)
                    detailReady.remove(row.expansionKey)
                } else {
                    expanded[row.expansionKey] = true
                    detailReady[row.expansionKey] = false
                }
                Unit
            }
            val animateDetails = row.kind == TimelineRowKind.DETAIL || row.kind == TimelineRowKind.HINT
            // 正文和历史行不做位移/淡入动画，避免流式增长与跟随滚动反复争夺布局。
            Box(Modifier.fillMaxWidth().padding(top = when {
                row.key == rows.firstOrNull()?.key -> BexStyle.xs * 0
                row.kind == TimelineRowKind.ACTIONS -> BexStyle.md
                row.kind in setOf(TimelineRowKind.STATUS, TimelineRowKind.THINKING, TimelineRowKind.TOOL,
                    TimelineRowKind.DETAIL, TimelineRowKind.HINT) -> BexStyle.sm
                else -> BexStyle.md
            }).animateItem(
                fadeInSpec = if (animateDetails) rowMotion.spec(true) else null,
                placementSpec = null,
                fadeOutSpec = if (animateDetails) rowMotion.spec(false) else null)) {
                when (row.kind) {
                    TimelineRowKind.CONTEXT_NOTE -> if(message != null) BexText(stringResource(R.string.context_projection_note, message.contextReplacements), style = BexTheme.caption, color = BexTheme.colors.muted)
                    TimelineRowKind.TIME -> if (message != null) BexText(
                        java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss z").format(java.time.Instant.ofEpochMilli(message.createdAt).atZone(java.time.ZoneId.systemDefault())),
                        Modifier.fillMaxWidth().padding(vertical = BexStyle.sm), color = BexTheme.colors.muted, style = BexTheme.caption)
                    TimelineRowKind.USER -> if (message != null) {
                        Row(Modifier.fillMaxWidth().padding(start = BexStyle.indent), horizontalArrangement = Arrangement.End, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            if (!busy && message.id == messages.lastOrNull()?.id) BexButton(onRetry, enabled = interactive) {
                                BexIcon(R.drawable.ic_retry, stringResource(R.string.chat_retry), tint = BexTheme.colors.error)
                            }
                            BexPanel(modifier = Modifier.weight(1f, fill = false), shape = BexShapes.panel, color = BexTheme.colors.selected) {
                                SelectionContainer {
                                    BexText(message.text, Modifier.widthIn(max = BexStyle.messageMax)
                                        .padding(horizontal = BexStyle.lg, vertical = BexStyle.md))
                                }
                            }
                        }
                    }
                    TimelineRowKind.TOOL -> Column(Modifier.fillMaxWidth()) {
                        val isExpanded = expanded[row.expansionKey] == true
                        LaunchedEffect(row.key, isExpanded) {
                            if (isExpanded) {
                                withFrameNanos { }
                                detailReady[row.expansionKey] = true
                            }
                        }
                        ToolProcessHeader(row.status, isExpanded, interactive, row.running, toggle,
                            loading = isExpanded && detailReady[row.expansionKey] != true)
                        androidx.compose.animation.AnimatedVisibility(
                            visible = isExpanded && detailReady[row.expansionKey] == true,
                            enter = expandVertically(animationSpec = rowMotion.spec(true), expandFrom = androidx.compose.ui.Alignment.Top),
                            exit = shrinkVertically(animationSpec = rowMotion.spec(false), shrinkTowards = androidx.compose.ui.Alignment.Bottom),
                        ) {
                            Column(Modifier.fillMaxWidth().heightIn(max = BexStyle.menuMax)
                                .verticalScroll(rememberScrollState())
                                .padding(start = BexStyle.md, top = BexStyle.xs),
                                verticalArrangement = Arrangement.spacedBy(BexStyle.xs)) {
                                ScreenReviewDetails(row.status?.operation, row.node?.callId,
                                    timeline.firstOrNull { it.id == row.messageId })
                                SelectionContainer { BexText(row.node?.text.orEmpty(), style = BexTheme.caption) }
                                row.status?.let { ToolProcessMetrics(it) }
                                row.status?.errorCode?.let { BexText(it, style = BexTheme.caption, color = BexTheme.colors.error) }
                            }
                        }
                    }
                    TimelineRowKind.SUMMARY -> if (message != null) CompletedProcess(message, expanded[row.expansionKey] == true, interactive, toggle)
                    TimelineRowKind.ACTIONS -> if (message != null) Column {
                        BexText(stringResource(R.string.cache_hit_summary,
                            cacheRateLabel(message.cacheUsage),
                            cacheRateLabel(cacheTotals[message.id] ?: CacheUsage())),
                            style = BexTheme.caption, color = BexTheme.colors.muted)
                        if (message.delivery != MessageDelivery.COMPLETE) {
                            BexText(stringResource(R.string.reply_interrupted), color = BexTheme.colors.muted)
                            if (message.id == messages.lastOrNull()?.id && !busy) BexButton(onRetry, enabled = interactive) { BexIcon(R.drawable.ic_retry, stringResource(R.string.chat_retry), tint = BexTheme.colors.error) }
                        }
                        ReplyActions(message, interactive, onSources)
                    }
                    TimelineRowKind.STATUS, TimelineRowKind.THINKING ->
                        TimelineProcessEntry(row, expanded[row.expansionKey] == true, interactive, toggle)
                    TimelineRowKind.DETAIL -> androidx.compose.animation.AnimatedVisibility(
                        visible = expanded[row.expansionKey] == true,
                        enter = expandVertically(animationSpec = rowMotion.spec(true), expandFrom = androidx.compose.ui.Alignment.Top),
                        exit = shrinkVertically(animationSpec = rowMotion.spec(false), shrinkTowards = androidx.compose.ui.Alignment.Bottom),
                    ) { Column(verticalArrangement = Arrangement.spacedBy(BexStyle.xs)) {
                        SelectionContainer { BexText(row.node?.text.orEmpty(), style = BexTheme.caption) }
                        row.status?.let { ToolProcessMetrics(it) }
                        row.status?.errorCode?.let { BexText(it, style = BexTheme.caption, color = BexTheme.colors.error) }
                    } }
                    TimelineRowKind.HINT -> androidx.compose.animation.AnimatedVisibility(
                        visible = expanded[row.expansionKey] == true,
                        enter = expandVertically(animationSpec = rowMotion.spec(true), expandFrom = androidx.compose.ui.Alignment.Top),
                        exit = shrinkVertically(animationSpec = rowMotion.spec(false), shrinkTowards = androidx.compose.ui.Alignment.Bottom),
                    ) { BexText(stringResource(R.string.process_details_unavailable), style = BexTheme.caption, color = BexTheme.colors.muted) }
                    TimelineRowKind.BODY -> row.block?.let {
                        val tableScroll = if (it.block.kind == MarkdownBlockKind.TABLE) tableScrolls.getOrPut(
                            row.messageId + ":" + it.block.offset + ":" + row.key.substringBeforeLast(":")) { ScrollState(0) } else null
                        MarkdownSliceContent(it, onOpenWebPage, interactive, tableScroll)
                    }
                }
            }
        }
    }
}

/** 所有状态使用同一个组合入口，连接、思考和总用时切换时保留原地文字过渡。 */
@Composable
private fun TimelineProcessEntry(row: TimelineRow, expanded: Boolean, interactive: Boolean, onClick: () -> Unit) {
    if (row.kind == TimelineRowKind.TOOL) {
        ToolProcessHeader(row.status, expanded, interactive, row.running, onClick)
        return
    }
    val label = when (row.kind) {
        TimelineRowKind.SUMMARY -> row.message?.durationMs?.let {
            stringResource(R.string.process_duration, it / 60_000, it / 1000 % 60)
        } ?: stringResource(R.string.process_history)
        TimelineRowKind.THINKING -> stringResource(if (row.running) R.string.process_thinking else R.string.process_thought)
        else -> stringResource(when (row.phase) {
            ConversationPhase.PREPARING, ConversationPhase.WAITING_MODEL -> R.string.process_connecting
            ConversationPhase.RESPONDING -> R.string.conversation_responding
            ConversationPhase.USING_TOOL -> R.string.conversation_using_tool
            ConversationPhase.FAILED -> R.string.conversation_failed
            ConversationPhase.CANCELLED -> R.string.conversation_cancelled
            else -> R.string.process_thinking
        })
    }
    ProcessHeader(label, row.running, expanded, interactive, onClick, arrow = row.kind != TimelineRowKind.STATUS)
}

/** 当前回答包含所有工具往返请求；累计只覆盖服务已报告的数据。 */
@Composable
private fun cacheRateLabel(usage: CacheUsage): String {
    val percent = usage.percent ?: return stringResource(R.string.cache_hit_unavailable)
    val value = String.format(java.util.Locale.getDefault(), "%.1f%%", percent)
    return if (usage.missingRequests > 0) stringResource(R.string.cache_hit_partial, value) else value
}
