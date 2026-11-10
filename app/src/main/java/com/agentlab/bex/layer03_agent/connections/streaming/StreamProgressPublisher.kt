package com.agentlab.bex.layer03_agent.connections.streaming

import com.agentlab.bex.layer03_agent.protocol.ProtocolTextGuard
import com.agentlab.bex.layer03_agent.protocol.AiProgress
import com.agentlab.bex.layer03_agent.protocol.AiException
import com.agentlab.bex.layer06_common.model.*

/** 按协议事件顺序累积思考和正文；仅发布时构造快照，结束时强制发布尾部。 */
internal class StreamProgressPublisher(private val sink: ((AiProgress) -> Unit)?) {
    private var previous = 0L
    private val parts = mutableListOf<Pair<TraceKind, StringBuilder>>()
    fun append(kind: TraceKind, text: String) {
        if (text.isEmpty() || sink == null) return
        if (parts.lastOrNull()?.first == kind) parts.last().second.append(text)
        else {
            if (parts.size >= 1024) throw AiException(ChatFailure.RESPONSE)
            parts.add(kind to StringBuilder(text))
        }
    }
    fun publish(text: () -> String, reasoning: () -> String, force: Boolean = false) {
        if (sink == null) return
        val now = System.nanoTime()
        if (!force && now - previous < 16_000_000) return
        previous = now
        // 异常正文暂不刷到界面，但继续收齐响应，在请求完成后交给Loop做文字纠错。
        val visible = try { ProtocolTextGuard.visible(text(), complete = force) }
        catch (e: AiException) { if (e.failure == ChatFailure.PROTOCOL_OUTPUT) return else throw e }
        var remaining = visible.length
        val output = parts.map { (kind, value) ->
            val content = if (kind == TraceKind.TEXT) value.toString().take(remaining).also { remaining -= it.length } else value.toString()
            OutputPart(kind, content)
        }.filter { it.text.isNotEmpty() }
        sink.invoke(AiProgress(visible, reasoning(), output, connected = true))
    }
}
