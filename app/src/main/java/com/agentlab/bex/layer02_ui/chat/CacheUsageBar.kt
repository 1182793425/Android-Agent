package com.agentlab.bex.layer02_ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.BexText
import com.agentlab.bex.layer02_ui.components.BexTheme
import com.agentlab.bex.layer06_common.model.CacheUsage
import com.agentlab.bex.layer06_common.model.ChatLiveSnapshot
import com.agentlab.bex.layer06_common.model.ChatMessage
import com.agentlab.bex.layer06_common.model.ChatRole
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** 生成中的这一轮也会给出缓存读数，避免输入框上方一直显示上一轮的数字。 */
private data class LiveCache(val messageId: String?, val usage: CacheUsage?)

/** 累计只统计服务真正报告过的请求；完全没有读数的回答计为缺失，用来标注“部分”。 */
private fun conversationCacheUsage(messages: List<ChatMessage>): CacheUsage? {
    var total = CacheUsage()
    var seen = false
    messages.filter { it.role == ChatRole.ASSISTANT }.forEach { message ->
        val usage = message.cacheUsage
        total += if (usage.reportedRequests + usage.missingRequests == 0) CacheUsage(missingRequests = 1) else usage
        if (usage.reportedRequests > 0) seen = true
    }
    return if (seen) total else null
}

/** 本轮与累计固定跟随在输入框上方并居中；本轮取正在生成的一轮，没有则取最近一条回答。 */
@Composable
internal fun CacheUsageBar(messages: List<ChatMessage>, liveState: StateFlow<ChatLiveSnapshot>,
    conversationId: String, modifier: Modifier = Modifier) {
    val live by produceState(LiveCache(null, null), liveState, conversationId) {
        liveState.map { snapshot ->
            val status = snapshot.executionStatus?.takeIf { it.conversationId == conversationId }
            LiveCache(status?.messageId, snapshot.message?.cacheUsage)
        }.distinctUntilChanged().collect { value = it }
    }
    val completed = remember(messages) { conversationCacheUsage(messages) }
    // 正在生成的这一轮还没落盘，累计要把它临时加进去，否则数字会滞后一轮。
    val pending = live.usage?.takeIf { live.messageId != null && messages.none { message -> message.id == live.messageId } }
    val total = remember(completed, pending) {
        when {
            completed == null && pending == null -> null
            completed == null -> pending
            pending == null -> completed
            else -> completed + pending
        }
    } ?: return
    val turn = live.usage?.takeIf { pending != null || it.reportedRequests > 0 }
        ?: messages.lastOrNull { it.role == ChatRole.ASSISTANT }?.cacheUsage ?: CacheUsage()
    BexText(stringResource(R.string.cache_inline_summary, cacheRateLabel(turn), cacheRateLabel(total)), modifier,
        style = BexTheme.caption, color = BexTheme.colors.muted, maxLines = 1, textAlign = TextAlign.Center)
}

/** 当前回答包含所有工具往返请求；累计只覆盖服务已报告的数据。 */
@Composable
internal fun cacheRateLabel(usage: CacheUsage): String {
    val percent = usage.percent ?: return stringResource(R.string.cache_hit_unavailable)
    val value = String.format(java.util.Locale.getDefault(), "%.1f%%", percent)
    return if (usage.missingRequests > 0) stringResource(R.string.cache_hit_partial, value) else value
}
