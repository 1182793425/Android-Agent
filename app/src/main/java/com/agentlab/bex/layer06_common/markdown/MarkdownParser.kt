package com.agentlab.bex.layer06_common.markdown

import java.net.URI

/** 单消息解析会话：追加时只解析未完成尾块，已提交的块实例保持不变。 */
class MarkdownParser {
    private val renderIndex = MarkdownRenderIndex()
    private var previous = ""
    private var stableEnd = 0
    private var stable = emptyList<MarkdownBlock>()

    fun parse(source: String, complete: Boolean): MarkdownDocument {
        if (!source.startsWith(previous)) { stableEnd = 0; stable = emptyList() }
        val blocks = stable.toMutableList()
        var position = stableEnd
        var committed = blocks.size
        var committedEnd = stableEnd
        fun lineEnd(start: Int): Int = source.indexOf('\n', start).let { if (it < 0) source.length else it + 1 }
        fun line(start: Int): String = source.substring(start, lineEnd(start)).trimEnd('\r', '\n')
        while (position < source.length) {
            val start = position
            val first = line(start)
            var end = lineEnd(start)
            var closed = end < source.length || source.endsWith('\n') || complete
            val fence = fencePattern.find(first)
            val heading = headingPattern.find(first)
            val kind: MarkdownBlockKind
            var text = first
            var level = 0
            var language = ""
            var rows = emptyList<List<String>>()
            when {
                first.isBlank() -> { position = end; committedEnd = end; continue }
                fence != null -> {
                    val marker = fence.groupValues[1]
                    language = fence.groupValues[2].trim().take(48)
                    val bodyStart = end
                    var bodyEnd = source.length
                    var found = false
                    while (end < source.length) {
                        val candidate = line(end).trim()
                        if (candidate.length >= marker.length && candidate.all { it == marker[0] }) {
                            bodyEnd = end; end = lineEnd(end); found = true; break
                        }
                        end = lineEnd(end)
                    }
                    text = source.substring(bodyStart, bodyEnd).removeSuffix("\n").removeSuffix("\r")
                    kind = if (language.lowercase() in setOf("mermaid", "diagram")) MarkdownBlockKind.DIAGRAM else MarkdownBlockKind.CODE
                    closed = found && (end < source.length || source.endsWith('\n') || complete)
                }
                heading != null -> {
                    kind = MarkdownBlockKind.HEADING
                    level = heading.groupValues[1].length
                    text = heading.groupValues[2].replace(Regex("\\s+#+\\s*$"), "")
                }
                rulePattern.matches(first.trim()) -> { kind = MarkdownBlockKind.RULE; text = "" }
                end < source.length && '|' in first && tableSeparator(line(end)) -> {
                    kind = MarkdownBlockKind.TABLE
                    val table = mutableListOf(splitCells(first))
                    end = lineEnd(end)
                    while (end < source.length && line(end).isNotBlank() && '|' in line(end)) {
                        table.add(splitCells(line(end))); end = lineEnd(end)
                    }
                    rows = table
                    text = ""
                    closed = complete || end < source.length && line(end).isBlank()
                }
                listPattern.containsMatchIn(first) -> {
                    kind = MarkdownBlockKind.LIST
                    text = first.trimStart().replaceFirst(Regex("^[-+*]\\s+"), "• ")
                }
                first.trimStart().startsWith('>') -> {
                    kind = MarkdownBlockKind.QUOTE
                    text = first.trimStart().removePrefix(">").removePrefix(" ")
                }
                else -> {
                    kind = MarkdownBlockKind.PARAGRAPH
                    while (end < source.length && line(end).isNotBlank() && !startsBlock(line(end))) end = lineEnd(end)
                    text = source.substring(start, end).trimEnd('\r', '\n')
                    closed = complete || end < source.length
                }
            }
            blocks.add(MarkdownBlock(start, kind, text, level, language, rows,
                if (kind in setOf(MarkdownBlockKind.CODE, MarkdownBlockKind.TABLE, MarkdownBlockKind.RULE)) emptyList() else inline(text),
                rows.map { row -> row.map(::inline) }))
            position = end
            if (closed) { committed = blocks.size; committedEnd = end }
        }
        stable = blocks.take(committed)
        stableEnd = committedEnd
        previous = source
        return MarkdownDocument(source, blocks, renderIndex.build(blocks))
    }

    private fun startsBlock(line: String) = headingPattern.containsMatchIn(line) || fencePattern.containsMatchIn(line) ||
        listPattern.containsMatchIn(line) || line.trimStart().startsWith('>') || rulePattern.matches(line.trim())

    companion object {
        private val fencePattern = Regex("^ {0,3}(`{3,}|~{3,})(.*)$")
        private val headingPattern = Regex("^ {0,3}(#{1,6})\\s+(.+)$")
        private val listPattern = Regex("^\\s*(?:[-+*]|\\d+[.)])\\s+")
        private val rulePattern = Regex("(?:\\*\\s*){3,}|(?:-\\s*){3,}|(?:_\\s*){3,}")
        private val inlinePattern = Regex("""`([^`]+)`|!?\[([^\]\r\n]*)\]\(([^\s)]+)\)|\*\*(.+?)\*\*|__(.+?)__|~~(.+?)~~|\*([^*\n]+)\*|_([^_\n]+)_""")
        private fun tableSeparator(line: String) = splitCells(line).let { cells ->
            cells.isNotEmpty() && cells.all { it.matches(Regex(":?-{3,}:?")) }
        }
        private fun splitCells(line: String): List<String> = line.trim().removePrefix("|").removeSuffix("|")
            .split(Regex("(?<!\\\\)\\|")).map { it.trim().replace("\\|", "|") }

        fun inline(text: String): List<MarkdownSpan> = buildList {
            var end = 0
            inlinePattern.findAll(text).forEach { match ->
                if (match.range.first > end) add(MarkdownSpan(text.substring(end, match.range.first)))
                val g = match.groupValues
                add(when {
                    g[1].isNotEmpty() -> MarkdownSpan(g[1], MarkdownSpanKind.CODE)
                    g[3].isNotEmpty() -> {
                        val safe = runCatching { URI(g[3]).let { it.scheme in setOf("https", "http") &&
                            !it.host.isNullOrBlank() && it.userInfo == null && g[3].none(Char::isISOControl) } }.getOrDefault(false)
                        MarkdownSpan(g[2].ifBlank { g[3] }, if (safe && !match.value.startsWith('!')) MarkdownSpanKind.LINK else MarkdownSpanKind.TEXT,
                            g[3].takeIf { safe && !match.value.startsWith('!') })
                    }
                    g[4].isNotEmpty() || g[5].isNotEmpty() -> MarkdownSpan(g[4].ifEmpty { g[5] }, MarkdownSpanKind.STRONG)
                    g[6].isNotEmpty() -> MarkdownSpan(g[6], MarkdownSpanKind.STRIKE)
                    else -> MarkdownSpan(g[7].ifEmpty { g[8] }, MarkdownSpanKind.EMPHASIS)
                })
                end = match.range.last + 1
            }
            if (end < text.length) add(MarkdownSpan(text.substring(end)))
        }
    }
}

/** 已完成文档按字符预算缓存，避免长会话滚回时反复解析；不缓存高频流式快照。 */
object MarkdownDocumentCache {
    private val documents = LinkedHashMap<String, MarkdownDocument>(16, 0.75f, true)
    private var characters = 0
    @Synchronized fun get(source: String): MarkdownDocument? = documents[source]
    @Synchronized fun put(document: MarkdownDocument) {
        if (document.source.length > 262_144 || documents.containsKey(document.source)) return
        documents[document.source] = document
        characters += document.source.length
        while (characters > 1_048_576 || documents.size > 128) {
            val first = documents.entries.iterator().next()
            characters -= first.key.length
            documents.remove(first.key)
        }
    }
}
