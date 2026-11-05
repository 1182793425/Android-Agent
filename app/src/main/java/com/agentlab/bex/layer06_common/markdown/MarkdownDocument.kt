package com.agentlab.bex.layer06_common.markdown

/** 本地 Markdown 子集，不执行 HTML、脚本或远程图片请求。 */
enum class MarkdownBlockKind { PARAGRAPH, HEADING, LIST, QUOTE, CODE, DIAGRAM, TABLE, RULE }
enum class MarkdownSpanKind { TEXT, STRONG, EMPHASIS, CODE, LINK, STRIKE }
data class MarkdownSpan(val text: String, val kind: MarkdownSpanKind = MarkdownSpanKind.TEXT, val url: String? = null)
data class MarkdownBlock(val offset: Int, val kind: MarkdownBlockKind, val text: String = "",
    val level: Int = 0, val language: String = "", val rows: List<List<String>> = emptyList(),
    val spans: List<MarkdownSpan> = emptyList(), val tableSpans: List<List<List<MarkdownSpan>>> = emptyList())
data class MarkdownRenderBlock(val block: MarkdownBlock, val part: Int = 0, val original: MarkdownBlock? = null)
data class MarkdownDocument(val source: String, val blocks: List<MarkdownBlock>,
    val renderBlocks: List<MarkdownRenderBlock> = blocks.map { MarkdownRenderBlock(it) })
