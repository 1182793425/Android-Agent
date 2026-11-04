package com.agentlab.bex.layer06_common.network

import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import java.io.InputStream

/** 有界 HTTP 传输封装，关闭动作由调用者登记，禁止重定向转发用户凭据。 */
object HttpTransport {
    data class Response(val status: Int, val headers: Map<String, List<String>>, val body: String)

    fun validEndpoint(value: String): Boolean = runCatching {
        val uri = URI(value)
        value.length <= 8192 && value.none { it.isISOControl() } && uri.scheme == "https" &&
            !uri.host.isNullOrBlank() && uri.userInfo == null && uri.fragment == null
    }.getOrDefault(false)

    fun request(
        endpoint: String, method: String, headers: Map<String, String>, body: String?,
        register: (() -> Unit) -> AutoCloseable, checkActive: () -> Unit,
        readTimeoutMillis: Int = 30_000,
        readBody: ((HttpURLConnection) -> String)? = null,
    ): Response {
        require(validEndpoint(endpoint))
        val connection = URL(endpoint).openConnection() as HttpURLConnection
        val resource = register { connection.disconnect() }
        try {
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 15_000
            connection.readTimeout = readTimeoutMillis
            connection.requestMethod = method
            headers.forEach { (key, value) -> connection.setRequestProperty(key, value) }
            checkActive()
            if (body != null) {
                connection.doOutput = true
                connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            checkActive()
            val status = connection.responseCode
            val text = if (status in 200..299 && status != 204) {
                readBody?.invoke(connection) ?: connection.inputStream.use { readLimited(it, checkActive) }
            } else ""
            checkActive()
            val responseHeaders = linkedMapOf<String, MutableList<String>>()
            // 第零项是状态行，没有字段名；逐项读取以兼容平台头映射中的空键。
            for (index in 1..256) {
                val name = connection.getHeaderFieldKey(index) ?: break
                responseHeaders.getOrPut(name) { mutableListOf() }.add(connection.getHeaderField(index).orEmpty())
            }
            return Response(status, responseHeaders, text)
        } finally { resource.close() }
    }

    fun readLimited(stream: InputStream, checkActive: () -> Unit): String = stream.bufferedReader(Charsets.UTF_8).use { reader ->
        val text = StringBuilder()
        val buffer = CharArray(8192)
        while (true) {
            checkActive()
            val count = reader.read(buffer)
            if (count < 0) break
            require(text.length + count <= 1_000_000) { "响应超过长度上限" }
            text.append(buffer, 0, count)
        }
        text.toString()
    }
}
