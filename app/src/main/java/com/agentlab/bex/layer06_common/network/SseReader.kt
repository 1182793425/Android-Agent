package com.agentlab.bex.layer06_common.network

import java.io.InputStream
import java.io.IOException

/** 有界 SSE 读取：空行分隔事件，支持多行 data、注释、CRLF 和 UTF-8 分片。 */
object SseReader {
    fun read(stream: InputStream, checkActive: () -> Unit, maxCharacters: Int = 16 * 1024 * 1024,
        maxEventCharacters: Int = 2 * 1024 * 1024, onData: (String) -> Boolean) {
        stream.bufferedReader(Charsets.UTF_8).use { reader ->
            val line = StringBuilder()
            val data = StringBuilder()
            var total = 0
            var first = true
            var afterCr = false
            fun dispatch(): Boolean {
                if (data.isEmpty()) return true
                val value = data.toString().removeSuffix("\n")
                data.setLength(0)
                return onData(value)
            }
            fun consume(): Boolean {
                val value = line.toString().removeSuffix("\r")
                line.setLength(0)
                if (value.isEmpty()) return dispatch()
                if (value == "data" || value.startsWith("data:")) {
                    val part = if (value == "data") "" else value.substring(5).removePrefix(" ")
                    data.append(part).append('\n')
                    if (data.length > maxEventCharacters) throw IOException("SSE 事件超过上限")
                }
                return true
            }
            val buffer = CharArray(4096)
            while (true) {
                checkActive()
                val count = reader.read(buffer)
                if (count == -1) {
                    if (line.isNotEmpty() && !consume()) return
                    dispatch()
                    return
                }
                total += count
                if (total > maxCharacters) throw IOException("SSE 响应超过上限")
                for (index in 0 until count) {
                    val next = buffer[index].code
                    if (first) { first = false; if (next == 0xFEFF) continue }
                    if (next == '\n'.code && afterCr) { afterCr = false; continue }
                    afterCr = next == '\r'.code
                    if (next == '\n'.code || afterCr) { if (!consume()) return }
                    else {
                        line.append(next.toChar())
                        if (line.length > maxEventCharacters) throw IOException("SSE 行超过上限")
                    }
                }
            }
        }
    }
}
