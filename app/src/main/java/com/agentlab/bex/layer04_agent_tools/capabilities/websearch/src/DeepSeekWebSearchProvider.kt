package com.agentlab.bex.layer04_agent_tools.capabilities.websearch.src


import com.agentlab.bex.layer03_agent.protocol.AiException
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer04_agent_tools.ToolContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL

/** 适配 DeepSeek 独立搜索与读取接口；密钥不传给重定向地址或目标网页。 */
class DeepSeekWebSearchProvider : WebSearchProvider {
    override fun supports(profile: ModelProfile): Boolean = runCatching {
        val uri = URI(profile.baseUrl)
        uri.scheme == "https" && uri.host.equals("api.deepseek.com", ignoreCase = true) && uri.port in listOf(-1, 443) &&
            uri.path.trimEnd('/') in listOf("", "/v1") && uri.userInfo == null && uri.query == null && uri.fragment == null &&
            profile.apiKey.isNotBlank() && profile.apiKey.none { it.isISOControl() }
    }.getOrDefault(false)

    private suspend fun post(profile: ModelProfile, path: String, body: JSONObject, context: ToolContext): JSONObject = context.blockingIo {
        if (!supports(profile)) throw AiException(ChatFailure.WEB_UNAVAILABLE)
        val connection = URL("https://api.deepseek.com/v1/tools/$path").openConnection() as HttpURLConnection
        val resource = context.registerResource { connection.disconnect() }
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 20_000
            connection.readTimeout = 45_000
            connection.requestMethod = "POST"
            connection.setRequestProperty("Authorization", "Bearer ${profile.apiKey}")
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.doOutput = true
            context.ensureActive()
            connection.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            context.ensureActive()
            val status = connection.responseCode
            if (status !in 200..299) throw AiException(when (status) {
                401 -> ChatFailure.AUTHENTICATION
                402, 429 -> ChatFailure.RATE_LIMIT
                400, 403, 404, 413, 422 -> ChatFailure.REQUEST_REJECTED
                else -> ChatFailure.NETWORK
            })
            val json = connection.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                val value = StringBuilder()
                val buffer = CharArray(8192)
                while (true) {
                    context.ensureActive()
                    val count = reader.read(buffer)
                    if (count < 0) break
                    if (value.length + count > 2_000_000) throw AiException(ChatFailure.CONTEXT_LIMIT)
                    value.append(buffer, 0, count)
                    context.reportProgress(ToolProgress(ToolProgressStep.READING, value.length.toLong(), unit = ToolProgressUnit.CHARACTERS))
                }
                JSONObject(value.toString())
            }
            context.ensureActive()
            json
        } catch (e: IOException) { throw AiException(ChatFailure.NETWORK)
        } catch (e: org.json.JSONException) { throw AiException(ChatFailure.RESPONSE)
        } finally { resource.close() }
    }

    override suspend fun search(profile: ModelProfile, query: String, count: Int, context: ToolContext): WebEvidence {
        val result = post(profile, "search", JSONObject().put("query", query).put("count", count).put("need_content", false), context)
        val input = result.getJSONArray("results")
        val sources = mutableListOf<WebReference>()
        val normalized = JSONArray()
        for (index in 0 until minOf(input.length(), count)) {
            val item = input.getJSONObject(index)
            val url = item.optString("url")
            if (!isValidWebSearchUrl(url)) continue
            val title = item.optString("title").takeIf { it.isNotBlank() } ?: url
            sources.add(WebReference(title, url))
            val summary = item.optString("summary").ifBlank { item.optString("snippet") }
            normalized.put(JSONObject().put("title", title).put("url", url).put("summary", summary.take(2500))
                .put("date", item.optString("date")).put("truncated", summary.length > 2500))
        }
        return WebEvidence("web_search", JSONObject().put("query", query).put("count", count).toString(),
            JSONObject().put("results", normalized).toString(), sources)
    }

    override suspend fun fetch(profile: ModelProfile, url: String, context: ToolContext): WebEvidence {
        val result = post(profile, "fetch", JSONObject().put("url", url), context)
        val content = result.getString("content")
        if (content.isBlank()) throw AiException(ChatFailure.RESPONSE)
        val title = result.optString("title").takeIf { it.isNotBlank() } ?: url
        return WebEvidence("web_fetch", JSONObject().put("url", url).toString(),
            JSONObject().put("title", title).put("url", url).put("content", content.take(16_000))
                .put("truncated", content.length > 16_000).put("original_characters", content.length).toString(),
            listOf(WebReference(title, url)))
    }
}
