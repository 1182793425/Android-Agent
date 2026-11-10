package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.ChatMessage

/** 来源通过应用统一覆盖页导航展示，返回时保留聊天位置。 */
@Composable
internal fun ReplySourcesPage(message: ChatMessage, onBack: () -> Unit, onOpenWebPage: (String) -> Boolean) {
    val sources = remember(message.webEvidence) {
        message.webEvidence.flatMap { it.sources }.filter {
            runCatching { java.net.URI(it.url).let { uri -> uri.scheme in listOf("https", "http") && !uri.host.isNullOrBlank() } }.getOrDefault(false)
        }.distinctBy { it.url }
    }
    var failed by remember(message.id) { mutableStateOf(false) }
    BexPanel(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            BexHeader(title = stringResource(R.string.web_sources_count, sources.size), leading = {
                BexButton(onBack) { BexIcon(R.drawable.ic_chevron_left, stringResource(R.string.close)) }
            })
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(BexStyle.lg),
                verticalArrangement = Arrangement.spacedBy(BexStyle.lg)) {
                if (failed) item(key = "error") {
                    BexText(stringResource(R.string.error_open_source), style = BexTheme.caption, color = BexTheme.colors.error)
                }
                if (sources.isEmpty()) item(key = "empty") { BexText(stringResource(R.string.web_no_sources)) }
                items(sources, key = { it.url }, contentType = { "source" }) { source ->
                    BexText(source.title.ifBlank { java.net.URI(source.url).host.orEmpty() },
                        Modifier.fillMaxWidth().clickable { failed = !onOpenWebPage(source.url) })
                }
            }
        }
    }
}
