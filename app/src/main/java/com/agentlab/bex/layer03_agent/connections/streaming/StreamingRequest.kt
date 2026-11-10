package com.agentlab.bex.layer03_agent.connections.streaming

import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer06_common.network.HttpTransport
import com.agentlab.bex.layer06_common.network.SseReader
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.EmptyCoroutineContext

/** 流式请求与取消共用一条传输路径，协议聚合器只负责事件与最终 JSON 转换。 */
internal object StreamingRequest {
    suspend fun execute(profile: ModelProfile, path: String, body: JSONObject, progress: ((AiProgress) -> Unit)?): JSONObject {
        if (!ConnectionValidation.valid(profile, requireModel = true)) throw AiException(ChatFailure.CONFIGURATION)
        if (profile.protocol == ConversationProtocol.OPENAI_CHAT_COMPLETIONS)
            body.put("stream_options", JSONObject().put("include_usage", true))
        val decoder = when (profile.protocol) {
            ConversationProtocol.OPENAI_CHAT_COMPLETIONS -> ChatCompletionStream(profile.model, progress)
            ConversationProtocol.OPENAI_RESPONSES -> ResponsesStream(progress)
            ConversationProtocol.ANTHROPIC_MESSAGES -> MessagesStream(progress)
        }
        val identity = currentCoroutineContext()[DeviceCallIdentity]
        return StreamRequestDeadline.run { onActivity ->
        suspendCancellableCoroutine { continuation ->
            val registered = AtomicReference<AutoCloseable?>()
            continuation.invokeOnCancellation { runCatching { registered.get()?.close() } }
            Dispatchers.IO.dispatch(EmptyCoroutineContext, Runnable {
                if (!continuation.isActive) return@Runnable
                fun checkActive() { if (!continuation.isActive) throw CancellationException() }
                continuation.resumeWith(runCatching {
                    try {
                        val auth = if (profile.protocol == ConversationProtocol.ANTHROPIC_MESSAGES)
                            mapOf("x-api-key" to profile.apiKey, "anthropic-version" to profile.anthropicVersion)
                        else mapOf("Authorization" to "Bearer ${profile.apiKey}")
                        val response = HttpTransport.request(ConnectionValidation.endpoint(profile, path), "POST",
                            auth + mapOf("Content-Type" to "application/json", "Accept" to "text/event-stream"),
                            body.put("stream", true).toString(), register = { close ->
                                val closed = AtomicBoolean(false)
                                val resource = AutoCloseable { if (closed.compareAndSet(false, true)) close() }
                                registered.set(resource)
                                if (!continuation.isActive) { resource.close(); throw CancellationException() }
                                resource
                            }, checkActive = ::checkActive, readTimeoutMillis = 90_000, readBody = { connection ->
                                checkActive()
                                ExecutionLog.record(identity?.conversation, identity?.turn,
                                    "stream:${profile.protocol}", "HTTP_CONNECTED")
                                progress?.invoke(AiProgress("", connected = true))
                                SseReader.read(connection.inputStream, ::checkActive) { data ->
                                    checkActive()
                                    if (StreamActivity.meaningful(data, profile.protocol)) onActivity()
                                    decoder.accept(data)
                                }
                                ""
                            })
                        if (response.status !in 200..299) throw AiException(when (response.status) {
                            401, 403 -> ChatFailure.AUTHENTICATION
                            402, 429 -> ChatFailure.RATE_LIMIT
                            413 -> ChatFailure.CONTEXT_LIMIT
                            400, 404, 405, 422 -> ChatFailure.REQUEST_REJECTED
                            else -> ChatFailure.NETWORK
                        }, httpStatus = response.status)
                        checkActive()
                        decoder.finish()
                    } catch (e: java.net.SocketTimeoutException) { throw AiException(ChatFailure.RESPONSE_TIMEOUT)
                    } catch (e: IOException) { throw AiException(ChatFailure.NETWORK)
                    } catch (e: org.json.JSONException) { throw AiException(ChatFailure.RESPONSE) }
                })
            })
        }
        }
    }
}

internal interface StreamDecoder {
    /** 返回 false 表示已收到协议结束事件，可以立即关闭连接。 */
    fun accept(data: String): Boolean
    fun finish(): JSONObject
}
