package com.agentlab.bex.layer02_ui.chat.markdown

import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.clickable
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
    var document by remember(id) { mutableStateOf<MarkdownDocument?>(if (streaming) null else MarkdownDocumentCache.get(text)) }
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
        if (previous?.first != text || previous?.second != streaming) {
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
        MarkdownBlockKind.DIAGRAM -> DiagramBlock(block)
        MarkdownBlockKind.TABLE -> Column(Modifier.fillMaxWidth().clip(BexShapes.panel)
            .background(BexTheme.colors.background).border(BexStyle.border, BexTheme.colors.border, BexShapes.panel)
            .horizontalScroll(tableScroll ?: rememberScrollState())) {
            val columns = block.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
            val cellWidth = BexStyle.messageMax / columns
            block.rows.forEachIndexed { rowIndex, row -> key(rowIndex) {
                Row(Modifier.height(IntrinsicSize.Min)) {
                    row.forEachIndexed { column, _ -> key(column) {
                        val text = block.tableSpans.getOrNull(rowIndex)?.getOrNull(column).orEmpty()
                        Box(Modifier.width(cellWidth).fillMaxHeight()
                            .background(if (rowIndex == 0) BexTheme.colors.selected else BexTheme.colors.background)
                            .border(BexStyle.border, BexTheme.colors.border).padding(BexStyle.sm)) {
                            RichText(text, onOpenLink, interactive, BexTheme.body)
                        }
                    } }
                }
            } }
        }
        MarkdownBlockKind.RULE -> BexPanel(Modifier.fillMaxWidth().height(BexStyle.border), color = BexTheme.colors.border) {}
        else -> SelectionContainer {
            RichText(block.spans, onOpenLink, interactive,
                if (block.kind == MarkdownBlockKind.HEADING) (if (block.level <= 2) BexTheme.title else BexTheme.heading) else BexTheme.body,
                modifier = if (block.kind == MarkdownBlockKind.QUOTE) Modifier.fillMaxWidth()
                    .clip(BexShapes.panel).background(BexTheme.colors.quoteBlock)
                    .padding(start = BexStyle.md, top = BexStyle.sm, bottom = BexStyle.sm)
                    else if (block.kind == MarkdownBlockKind.LIST) Modifier.padding(start = BexStyle.md) else Modifier,
                muted = block.kind == MarkdownBlockKind.QUOTE)
        }
    }
}

@Composable
private fun DiagramBlock(block: MarkdownBlock) {
    Column(Modifier.fillMaxWidth().clip(BexShapes.panel)
        .background(BexTheme.colors.codeBlock)
        .border(BexStyle.border, BexTheme.colors.border, BexShapes.panel)
        .padding(BexStyle.md), verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
        BexText(block.language.ifBlank { "Diagram" }, style = BexTheme.caption, color = BexTheme.colors.muted)
        block.text.lineSequence().filter { it.isNotBlank() && !it.trimStart().startsWith("%%") }
            .forEachIndexed { index, line ->
                BexPanel(shape = BexShapes.panel, color = BexTheme.colors.background) {
                    BexText(line.trim(), Modifier.fillMaxWidth().padding(BexStyle.sm), style = BexTheme.body)
                }
                if (index < block.text.lineSequence().count { it.isNotBlank() && !it.trimStart().startsWith("%%") } - 1)
                    BexText("↓", style = BexTheme.caption, color = BexTheme.colors.muted)
            }
    }
}

@Suppress("DEPRECATION")
@Composable
private fun CodeBlock(block: MarkdownBlock, interactive: Boolean, showHeader: Boolean = true, copyText: String = block.text) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(block.offset) { mutableStateOf(false) }
    val codeColors = BexTheme.colors
    val highlighted = remember(block.text, block.language, codeColors) { highlightCode(block.text, block.language, codeColors) }
    Column(Modifier.fillMaxWidth().clip(BexShapes.panel)
        .background(BexTheme.colors.selected.copy(alpha = 0.5f))
        .border(BexStyle.border, BexTheme.colors.border, BexShapes.panel)
        .padding(BexStyle.md), verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
            if (showHeader) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                BexText(block.language.ifBlank { stringResource(R.string.markdown_code) }, style = BexTheme.caption, color = BexTheme.colors.muted)
                BexText(stringResource(if (copied) R.string.markdown_copied else R.string.markdown_copy),
                    Modifier.clip(BexShapes.active).background(BexTheme.colors.selected)
                        .clickable(enabled = interactive) { clipboard.setText(AnnotatedString(copyText)); copied = true }
                        .padding(horizontal = BexStyle.sm, vertical = BexStyle.xs), style = BexTheme.caption)
            }
            SelectionContainer {
                BasicText(highlighted,
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    style = BexTheme.code.copy(color = BexTheme.colors.text))
            }
    }
}

private fun highlightCode(source: String, language: String, colors: BexColors): AnnotatedString {
    val lang = language.lowercase().substringBefore(' ')
    val keywords = when (lang) {
        "kotlin", "kt" -> setOf("fun", "val", "var", "class", "object", "interface", "return", "if", "else", "when", "for", "while", "do", "in", "is", "as", "import", "package", "public", "private", "internal", "override", "suspend", "this", "super", "try", "catch", "finally", "throw", "data", "sealed", "enum", "companion", "true", "false", "null")
        "java" -> setOf("class", "interface", "enum", "return", "if", "else", "for", "while", "do", "switch", "case", "break", "continue", "new", "this", "super", "public", "private", "protected", "static", "final", "void", "extends", "implements", "throw", "try", "catch", "true", "false", "null")
        "js", "javascript", "ts", "typescript", "jsx", "tsx" -> setOf("const", "let", "var", "function", "return", "if", "else", "for", "while", "do", "switch", "case", "break", "continue", "new", "this", "class", "extends", "import", "export", "from", "default", "async", "await", "try", "catch", "throw", "true", "false", "null", "undefined")
        "py", "python" -> setOf("def", "class", "return", "if", "elif", "else", "for", "while", "in", "is", "not", "and", "or", "import", "from", "as", "with", "async", "await", "try", "except", "finally", "raise", "yield", "pass", "break", "continue", "True", "False", "None")
        "json" -> setOf("true", "false", "null")
        "sh", "bash", "shell" -> setOf("if", "then", "else", "fi", "for", "in", "do", "done", "case", "esac", "function", "export", "local", "return")
        else -> emptySet()
    }
    val hashComments = lang in setOf("py", "python", "sh", "bash", "shell", "yaml", "yml", "toml")
    val pattern = Regex("\\\"(?:\\\\.|[^\\\"\\\\])*\\\"|'(?:\\\\.|[^'\\\\])*'|//[^\\n]*|${if (hashComments) "#[^\\n]*|" else ""}/\\*[\\s\\S]*?\\*/|\\b[0-9]+(?:\\.[0-9]+)?(?:[eE][+-]?[0-9]+)?\\b|\\b[A-Za-z_][A-Za-z0-9_]*\\b")
    return buildAnnotatedString {
        var cursor = 0
        pattern.findAll(source).forEach { match ->
            append(source.substring(cursor, match.range.first))
            val value = match.value
            val color = when {
                value.startsWith('"') || value.startsWith('\'') -> colors.brand
                value.startsWith("//") || value.startsWith("/*") || (hashComments && value.startsWith('#')) -> colors.muted
                value.firstOrNull()?.isDigit() == true -> colors.accent
                value in keywords -> colors.error
                value.firstOrNull()?.isUpperCase() == true -> colors.brand
                source.substring(match.range.last + 1).dropWhile(Char::isWhitespace).startsWith('(') -> colors.accent
                else -> null
            }
            if (color == null) append(value) else withStyle(SpanStyle(color = color)) { append(value) }
            cursor = match.range.last + 1
        }
        append(source.substring(cursor))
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
