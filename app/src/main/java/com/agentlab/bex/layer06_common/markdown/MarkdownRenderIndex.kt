package com.agentlab.bex.layer06_common.markdown

/** 后台生成有界排版单元；长代码、表格和无空行正文也不能成为一个巨型列表项。 */
internal class MarkdownRenderIndex {
    private var previous = java.util.IdentityHashMap<MarkdownBlock, List<MarkdownRenderBlock>>()
    fun build(blocks: List<MarkdownBlock>): List<MarkdownRenderBlock> {
        val next = java.util.IdentityHashMap<MarkdownBlock, List<MarkdownRenderBlock>>()
        val result = blocks.flatMap { block ->
            (previous[block] ?: split(block)).also { next[block] = it }
        }
        previous = next
        return result
    }
    private fun split(block: MarkdownBlock): List<MarkdownRenderBlock> {
        if (block.kind == MarkdownBlockKind.TABLE) {
            val columns = block.rows.maxOfOrNull { it.size } ?: 0
            return block.rows.indices.chunked(16).mapIndexed { part, indices ->
                MarkdownRenderBlock(block.copy(rows = indices.map { index ->
                    block.rows[index] + List(columns - block.rows[index].size) { "" }
                }, tableSpans = indices.map { index ->
                    val spans = block.tableSpans.getOrNull(index).orEmpty()
                    spans + List(columns - spans.size) { emptyList<MarkdownSpan>() }
                }), part)
            }
        }
        if (block.kind == MarkdownBlockKind.CODE) {
            val chunks = textChunks(block.text, 4096, 64)
            return chunks.mapIndexed { part, text -> MarkdownRenderBlock(block.copy(text = text), part,
                block.takeIf { part == 0 }) }
        }
        if (block.spans.sumOf { it.text.length } <= 2048) return listOf(MarkdownRenderBlock(block))
        val chunks = mutableListOf<List<MarkdownSpan>>()
        var current = mutableListOf<MarkdownSpan>()
        var length = 0
        block.spans.forEach { span ->
            var offset = 0
            while (offset < span.text.length) {
                if (length >= 2048) { chunks.add(current); current = mutableListOf(); length = 0 }
                var end = minOf(span.text.length, offset + 2048 - length)
                if (end < span.text.length && end > offset && span.text[end - 1].isHighSurrogate() && span.text[end].isLowSurrogate()) end--
                if (end == offset) { chunks.add(current); current = mutableListOf(); length = 0; continue }
                current.add(span.copy(text = span.text.substring(offset, end)))
                length += end - offset
                offset = end
            }
        }
        if (current.isNotEmpty()) chunks.add(current)
        return chunks.mapIndexed { part, spans -> MarkdownRenderBlock(block.copy(text = "", spans = spans), part) }
    }
    private fun textChunks(text: String, limit: Int, lines: Int): List<String> {
        if (text.isEmpty()) return listOf("")
        val result = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            var end = minOf(start + limit, text.length)
            var cursor = start
            var count = 0
            while (cursor < end) {
                if (text[cursor++] == '\n' && ++count >= lines) { end = cursor; break }
            }
            if (end < text.length && text[end - 1].isHighSurrogate() && text[end].isLowSurrogate()) end--
            result.add(text.substring(start, end)); start = end
        }
        return result
    }
}
