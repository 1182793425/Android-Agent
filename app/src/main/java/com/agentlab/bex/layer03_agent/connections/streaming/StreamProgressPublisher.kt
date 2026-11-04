package com.agentlab.bex.layer03_agent.connections.streaming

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
        sink.invoke(AiProgress(text(), reasoning(), parts.map { OutputPart(it.first, it.second.toString()) }, connected = true))
    }
}
