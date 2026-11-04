package com.agentlab.bex.layer03_agent.connections.streaming

import com.agentlab.bex.layer03_agent.protocol.AiProgress

/** 在构建累计字符串前限频，避免每个 token 都复制越来越长的正文和思考。 */
internal class StreamProgressPublisher(private val sink: ((AiProgress) -> Unit)?) {
    private var previous = 0L
    fun publish(text: () -> String, reasoning: () -> String) {
        if (sink == null) return
        val now = System.nanoTime()
        if (now - previous < 30_000_000) return
        previous = now
        sink.invoke(AiProgress(text(), reasoning()))
    }
}
