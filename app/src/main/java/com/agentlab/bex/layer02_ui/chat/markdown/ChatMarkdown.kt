package com.agentlab.bex.layer02_ui.chat.markdown

import androidx.compose.foundation.clickable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextDecoration
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.markdown.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext

/** 同一队列串行解析所有可见会话目标，不与 UI 线程竞争正文解析。 */
private val markdownDispatcher = Dispatchers.Default.limitedParallelism(1)

@Composable
internal fun rememberMarkdownDocument(id: String, text: String, streaming: Boolean): MarkdownDocument? {
    val targets = remember(id) { Channel<Pair<String, Boolean>>(Channel.CONFLATED) }
    var document by remember(id) { mutableStateOf<MarkdownDocument?>(null) }
    val currentText by rememberUpdatedState(text)
    val submitted = remember(id) { arrayOfNulls<Pair<String, Boolean>>(1) }
    LaunchedEffect(id) {
        // 历史只读缓存；流式解析器在后台创建，并持续复用至终态。
        var parser: MarkdownParser? = null
        for ((source, running) in targets) {
            val parsed = withContext(markdownDispatcher) {
                val cached = if (running) null else MarkdownDocumentCache.get(source)
                val result = cached ?: run {
                    val session = parser ?: MarkdownParser().also { parser = it }
                    session.parse(source, !running).also { if (!running) MarkdownDocumentCache.put(it) }
                }
                result.takeIf { currentText.startsWith(source) }
            }
            if (parsed != null) {
                // 与显示帧对齐发布，后台分片再密也不在同一帧反复提交排版状态。
                withFrameNanos { }
                document = parsed
            }
            if (!running) parser = null
        }
    }
    SideEffect {
        val previous = submitted[0]
        if (previous?.first !== text || previous?.second != streaming) {
            submitted[0] = text to streaming
            targets.trySend(text to streaming)
        }
    }
    DisposableEffect(id) { onDispose { targets.close() } }
    return document
}

@Composable
internal fun MarkdownSliceContent(slice: MarkdownRenderBlock, onOpenLink: (String) -> Boolean, interactive: Boolean,
    tableScroll: ScrollState? = null) {
    MarkdownBlockContent(slice.block, onOpenLink, interactive, slice.part == 0, slice.original?.text, tableScroll)
}

@Composable
internal fun MarkdownBlockContent(block: MarkdownBlock, onOpenLink: (String) -> Boolean, interactive: Boolean,
    firstPart: Boolean = true, originalCode: String? = null, tableScroll: ScrollState? = null) {
    when (block.kind) {
        MarkdownBlockKind.CODE -> CodeBlock(block, interactive, firstPart, originalCode ?: block.text)
        MarkdownBlockKind.TABLE -> Column(Modifier.horizontalScroll(tableScroll ?: rememberScrollState())) {
            block.rows.forEachIndexed { index, row -> key(index) {
                Row {
                    row.indices.forEach { cell -> key(cell) {
                        Box(Modifier.width(BexStyle.messageMax / 2).padding(BexStyle.sm)) {
                            val spans = block.tableSpans.getOrNull(index)?.getOrNull(cell).orEmpty()
                            RichText(spans, onOpenLink, interactive, BexTheme.body)
                        }
                    } }
                }
                if (firstPart && index == 0) BexPanel(Modifier.fillMaxWidth().height(BexStyle.border), color = BexTheme.colors.border) {}
            } }
        }
        MarkdownBlockKind.RULE -> BexPanel(Modifier.fillMaxWidth().height(BexStyle.border), color = BexTheme.colors.border) {}
        else -> SelectionContainer {
            RichText(block.spans, onOpenLink, interactive,
                if (block.kind == MarkdownBlockKind.HEADING) (if (block.level <= 2) BexTheme.title else BexTheme.heading) else BexTheme.body,
                modifier = if (block.kind == MarkdownBlockKind.QUOTE) Modifier.padding(start = BexStyle.md) else Modifier,
                muted = block.kind == MarkdownBlockKind.QUOTE)
        }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun CodeBlock(block: MarkdownBlock, interactive: Boolean, showHeader: Boolean = true, copyText: String = block.text) {
    val clipboard = LocalClipboardManager.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
            if (showHeader) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BexText(block.language.ifBlank { stringResource(R.string.markdown_code) }, style = BexTheme.caption, color = BexTheme.colors.muted)
                BexText(stringResource(R.string.markdown_copy), Modifier.clickable(enabled = interactive) {
                    clipboard.setText(AnnotatedString(copyText))
                }, style = BexTheme.caption)
            }
            SelectionContainer {
                BexText(block.text, Modifier.horizontalScroll(rememberScrollState()), style = BexTheme.body.copy(fontFamily = FontFamily.Monospace))
            }
    }
}

@Composable
private fun RichText(spans: List<MarkdownSpan>, onOpenLink: (String) -> Boolean, interactive: Boolean,
    style: TextStyle, modifier: Modifier = Modifier, muted: Boolean = false) {
    val colors = BexTheme.colors
    val latestOpen by rememberUpdatedState(onOpenLink)
    val latestInteractive by rememberUpdatedState(interactive)
    val annotated = remember(spans, colors) {
        buildAnnotatedString {
            spans.forEach { span ->
                val mark = when (span.kind) {
                    MarkdownSpanKind.CODE -> SpanStyle(fontFamily = FontFamily.Monospace)
                    MarkdownSpanKind.EMPHASIS -> SpanStyle(fontStyle = FontStyle.Italic)
                    MarkdownSpanKind.STRIKE -> SpanStyle(textDecoration = TextDecoration.LineThrough)
                    else -> SpanStyle()
                }
                if (span.kind == MarkdownSpanKind.LINK && span.url != null) {
                    withLink(LinkAnnotation.Url(span.url, TextLinkStyles(SpanStyle(color = colors.accent, textDecoration = TextDecoration.Underline))) {
                        if (latestInteractive) latestOpen(span.url)
                    }) { append(span.text) }
                } else withStyle(mark) { append(span.text) }
            }
        }
    }
    BasicText(annotated, modifier, style = style.copy(color = if (muted) colors.muted else colors.text,
        fontWeight = BexTheme.defaultWeight))
}
