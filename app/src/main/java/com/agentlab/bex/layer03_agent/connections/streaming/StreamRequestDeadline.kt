package com.agentlab.bex.layer03_agent.connections.streaming

import com.agentlab.bex.layer03_agent.protocol.AiException
import com.agentlab.bex.layer06_common.model.ChatFailure
import kotlinx.coroutines.*
import java.util.concurrent.atomic.AtomicLong

/** 心跳不算有效输出；超时通过取消请求协程触发实际HTTP连接关闭。 */
internal object StreamRequestDeadline {
    suspend fun <T : Any> run(idleMillis: Long = 90_000, totalMillis: Long = 300_000,
        block: suspend (onActivity: () -> Unit) -> T): T {
        require(idleMillis > 0 && totalMillis > 0)
        return withTimeoutOrNull(totalMillis) {
            coroutineScope {
                val last = AtomicLong(System.nanoTime())
                val monitor = launch {
                    while (isActive) {
                        delay(minOf(1000, idleMillis))
                        if ((System.nanoTime() - last.get()) / 1_000_000 >= idleMillis)
                            throw AiException(ChatFailure.RESPONSE_TIMEOUT)
                    }
                }
                try { block { last.set(System.nanoTime()) } }
                finally { monitor.cancel() }
            }
        } ?: throw AiException(ChatFailure.RESPONSE_TIMEOUT)
    }
}
