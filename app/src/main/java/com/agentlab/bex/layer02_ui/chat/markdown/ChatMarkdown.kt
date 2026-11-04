package com.agentlab.bex.layer02_ui.chat.markdown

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

/** 每条消息独立解析会话；后台串行消费最新目标，流式终态直接复用已完成块。 */
@Composable
internal fun ChatMarkdown(id: String, text: String, streaming: Boolean, onOpenLink: (String) -> Boolean,
    interactive: Boolean, modifier: Modifier = Modifier) {
    val parser = remember(id) { MarkdownParser() }
    val targets = remember(id) { Channel<Pair<String, Boolean>>(Channel.CONFLATED) }
    var document by remember(id) { mutableStateOf(MarkdownDocumentCache.get(text)) }
    val currentText by rememberUpdatedState(text)
    LaunchedEffect(id) {
        for ((source, running) in targets) {
            val parsed = withContext(Dispatchers.Default) {
                if (running) parser.parse(source, false) else MarkdownDocumentCache.get(source) ?: parser.parse(source, true)
            }
            // 追加期间允许先展示已解析前缀，全文被纠正时不发布旧文档。
            if (currentText.startsWith(source)) document = parsed
            if (!running) MarkdownDocumentCache.put(parsed)
        }
    }
    LaunchedEffect(text, streaming) { targets.trySend(text to streaming) }
    DisposableEffect(id) { onDispose { targets.close() } }
    val parsed = document?.takeIf { text.startsWith(it.source) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
        if (parsed == null) BexText(text)
        else parsed.blocks.forEach { block -> key(block.offset) {
            MarkdownBlockContent(block, onOpenLink, interactive)
        } }
    }
}

@Composable
private fun MarkdownBlockContent(block: MarkdownBlock, onOpenLink: (String) -> Boolean, interactive: Boolean) {
    when (block.kind) {
        MarkdownBlockKind.CODE -> CodeBlock(block, interactive)
        MarkdownBlockKind.TABLE -> Column(Modifier.horizontalScroll(rememberScrollState())) {
            block.rows.forEachIndexed { index, row -> key(index) {
                Row {
                    row.indices.forEach { cell -> key(cell) {
                        Box(Modifier.width(BexStyle.messageMax / 2).padding(BexStyle.sm)) {
                            val spans = block.tableSpans.getOrNull(index)?.getOrNull(cell).orEmpty()
                            RichText(spans, onOpenLink, interactive, BexTheme.body)
                        }
                    } }
                }
                if (index == 0) BexPanel(Modifier.fillMaxWidth().height(BexStyle.border), color = BexTheme.colors.border) {}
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
private fun CodeBlock(block: MarkdownBlock, interactive: Boolean) {
    val clipboard = LocalClipboardManager.current
    BexPanel(color = BexTheme.colors.panel, shape = BexShapes.panel) {
        Column(Modifier.fillMaxWidth().padding(BexStyle.md), verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BexText(block.language.ifBlank { stringResource(R.string.markdown_code) }, style = BexTheme.caption, color = BexTheme.colors.muted)
                BexButton({ clipboard.setText(AnnotatedString(block.text)) }, enabled = interactive) {
                    BexText(stringResource(R.string.markdown_copy), style = BexTheme.caption)
                }
            }
            SelectionContainer {
                BexText(block.text, Modifier.horizontalScroll(rememberScrollState()), style = BexTheme.body.copy(fontFamily = FontFamily.Monospace))
            }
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
                    MarkdownSpanKind.CODE -> SpanStyle(fontFamily = FontFamily.Monospace, background = colors.panel)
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
