package com.agentlab.bex.layer03_agent.protocol

import com.agentlab.bex.layer06_common.model.ChatFailure

/** 私有工具标记不能冒充回答或成为执行入口；代码示例中的字面标记仍可显示。 */
object ProtocolTextGuard {
    private val marker = Regex("<[/]?[｜|]+DSML[｜|]+", RegexOption.IGNORE_CASE)
    private val prefixes = listOf("<｜DSML｜", "<｜｜DSML｜｜", "<|DSML|", "<||DSML||")
        .flatMap { listOf(it, it.replace("<", "</")) }

    fun validate(text: String) { visible(text, complete = true) }

    /** 流中暂存末尾未闭合的标记前缀，防止分片把协议字符先刷到界面。 */
    fun visible(text: String, complete: Boolean = false): String {
        var quote = '\u0000'
        var quoteSize = 0
        var index = 0
        while (index < text.length) {
            val char = text[index]
            if (char == '`' || char == '~') {
                var end = index + 1
                while (end < text.length && text[end] == char) end++
                val size = end - index
                if (quote == '\u0000' && (char == '`' || size >= 3)) { quote = char; quoteSize = size }
                else if (quote == char && size == quoteSize) { quote = '\u0000'; quoteSize = 0 }
                index = end
                continue
            }
            if (quote == '\u0000' && char == '<') {
                if (marker.matchAt(text, index) != null) throw AiException(ChatFailure.PROTOCOL_OUTPUT, protocolText = text.take(16_000))
                if (text.length - index <= 14) {
                    val tail = text.substring(index)
                    if (prefixes.any { it.startsWith(tail, ignoreCase = true) }) {
                        if (!complete) return text.substring(0, index)
                        if (tail.length >= 3) throw AiException(ChatFailure.PROTOCOL_OUTPUT, protocolText = text.take(16_000))
                    }
                }
            }
            index++
        }
        return text
    }
}
