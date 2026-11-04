package com.agentlab.bex.layer04_agent.connections

import com.agentlab.bex.layer04_agent.protocol.*
import com.agentlab.bex.layer05_common.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.io.IOException

/** DeepSeek Chat Completions 适配器。HTTPS 固定端点，禁止重定向转发凭据。 */
class DeepSeekConnection : AiConnection {
    override val providerId = "deepseek"
    override val displayName = "DeepSeek"
    override suspend fun complete(request: AiRequest): AiReply = withContext(Dispatchers.IO) {
        val connection = URL("https://api.deepseek.com/chat/completions").openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 20_000
            connection.readTimeout = 120_000
            connection.doOutput = true
            connection.setRequestProperty("Authorization", "Bearer ${request.settings.apiKey}")
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            val messages = JSONArray()
            request.messages.forEach {
                messages.put(JSONObject().put("role", it.role.name.lowercase(java.util.Locale.ROOT)).put("content", it.contextText()))
            }
            val body = JSONObject().put("model", request.settings.model).put("messages", messages)
                .put("stream", false).put("thinking", JSONObject().put("type", if (request.settings.thinking == ThinkingEffort.OFF) "disabled" else "enabled"))
            if (request.settings.thinking != ThinkingEffort.OFF) {
                body.put("reasoning_effort", request.settings.thinking.name.lowercase(java.util.Locale.ROOT))
            }
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            if (status !in 200..299) throw AiException(when (status) {
                401, 403 -> ChatFailure.AUTHENTICATION
                402, 429 -> ChatFailure.RATE_LIMIT
                400, 413, 422 -> ChatFailure.CONTEXT_LIMIT
                else -> ChatFailure.NETWORK
            })
            val json = connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONObject(it.readText()) }
            val choice = json.getJSONArray("choices").getJSONObject(0)
            // 不把截断、不支持的工具调用或空响应记成成功回复。
            if (choice.optString("finish_reason") != "stop") throw AiException(ChatFailure.RESPONSE)
            val text = choice.getJSONObject("message").optString("content").takeIf { it.isNotBlank() && it != "null" }
                ?: throw AiException(ChatFailure.RESPONSE)
            AiReply(text, providerId, json.optString("model", request.settings.model))
        } catch (e: IOException) {
            throw AiException(ChatFailure.NETWORK)
        } catch (e: org.json.JSONException) {
            throw AiException(ChatFailure.RESPONSE)
        } finally { connection.disconnect() }
    }
}
