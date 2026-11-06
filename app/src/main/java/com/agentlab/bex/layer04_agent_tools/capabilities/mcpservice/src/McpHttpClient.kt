package com.agentlab.bex.layer04_agent_tools.capabilities.mcpservice.src

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer06_common.network.HttpTransport
import com.agentlab.bex.layer06_common.network.SseReader
import kotlinx.coroutines.*
import org.json.JSONObject
import java.net.HttpURLConnection

/** Streamable HTTP 客户端，支持 JSON 与 SSE 响应，不启动本地 stdio 服务器。 */
class McpHttpClient(private val config: CapabilityConfig, private val context: ToolContext) {
    private var session: String? = null
    private var version = "2025-11-25"
    private var nextId = 0
    private var progressToken: String? = null
    private var lastProgress = -1.0

    suspend fun <T> useSession(block: suspend McpHttpClient.() -> T): T = try {
        context.reportProgress(ToolProgress(ToolProgressStep.CONNECTING))
        val initialized = rpc("initialize", JSONObject().put("protocolVersion", version)
            .put("capabilities", JSONObject()).put("clientInfo", JSONObject().put("name", "BEX").put("version", "0.1.0")))
        version = initialized.getString("protocolVersion")
        require(version in setOf("2025-11-25", "2025-06-18", "2025-03-26")) { "MCP 协议版本不支持" }
        require(initialized.optJSONObject("capabilities")?.has("tools") == true) { "服务未声明工具能力" }
        send(JSONObject().put("jsonrpc", "2.0").put("method", "notifications/initialized"), null)
        block()
    } finally {
        // 会话关闭独立于已经取消的调用，失败不重试，也不覆盖已经执行的工具结果。
        if (session != null) withContext(NonCancellable) {
            context.reportProgress(ToolProgress(ToolProgressStep.FINISHING))
            val cleanup = ToolContext(context.settings)
            try {
                val closed = withTimeoutOrNull(2_000) {
                    cleanup.blockingIo {
                        val response = HttpTransport.request(config.endpoint, "DELETE", headers(), null,
                            cleanup::registerResource, cleanup::ensureActive)
                        // 不支持终止与会话已不存在无需重试；真实权限或服务故障返回给模型。
                        if (response.status in setOf(401, 403)) throw SecurityException("MCP 会话终止权限不足: HTTP ${response.status}")
                        require(response.status in 200..299 || response.status in setOf(404, 405)) {
                            "MCP 会话终止失败: HTTP ${response.status}"
                        }
                    }
                    true
                }
                if (closed != true) context.recordCleanupFailure(IllegalStateException("MCP 会话终止超时"))
            } catch (e: Throwable) {
                context.recordCleanupFailure(e)
            } finally {
                if (!cleanup.releaseResources()) context.recordCleanupFailure(
                    cleanup.resourceFailure ?: IllegalStateException("MCP 清理连接关闭失败"))
            }
        }
    }

    suspend fun listTools(): List<CapabilityOperation> {
        val tools = mutableListOf<CapabilityOperation>()
        val cursors = mutableSetOf<String>()
        var cursor: String? = null
        repeat(10) {
            val result = rpc("tools/list", JSONObject().apply { cursor?.let { put("cursor", it) } })
            val array = result.getJSONArray("tools")
            for (index in 0 until array.length()) {
                val item = array.getJSONObject(index)
                val schema = item.getJSONObject("inputSchema")
                require(schema.optString("type") == "object" && schema.toString().length <= 24_000)
                val operation = CapabilityOperation(item.getString("name"), item.optString("description").take(4000), schema.toString())
                require(operation.name.isNotBlank() && operation.name.length <= 128 && tools.none { it.name == operation.name })
                tools.add(operation)
                require(tools.size <= 100) { "MCP 工具数量超过上限" }
            }
            cursor = result.optString("nextCursor").takeIf { it.isNotBlank() }
            if (cursor == null) return tools
            require(cursors.add(cursor!!)) { "服务返回重复分页游标" }
        }
        throw IllegalArgumentException("MCP 工具分页超过上限")
    }

    suspend fun callTool(name: String, arguments: JSONObject): JSONObject {
        context.reportProgress(ToolProgress(ToolProgressStep.EXECUTING))
        val token = java.util.UUID.randomUUID().toString()
        progressToken = token
        lastProgress = -1.0
        return try {
            rpc("tools/call", JSONObject().put("name", name).put("arguments", arguments)
                .put("_meta", JSONObject().put("progressToken", token)))
        } finally { progressToken = null }
    }

    private suspend fun rpc(method: String, params: JSONObject): JSONObject {
        val id = ++nextId
        val response = send(JSONObject().put("jsonrpc", "2.0").put("id", id).put("method", method).put("params", params), id)
        val message = JSONObject(response)
        require(message.optString("jsonrpc") == "2.0" && message.opt("id")?.toString() == id.toString())
        require(!message.has("error")) { "MCP 服务返回协议错误: ${message.opt("error")}" }
        return message.getJSONObject("result")
    }

    private fun headers(): Map<String, String> = CapabilityCatalog.headers(config)
        .filterKeys { it.lowercase() !in setOf("accept", "content-type") } +
        mapOf("Accept" to "application/json, text/event-stream", "Content-Type" to "application/json", "MCP-Protocol-Version" to version) +
        (session?.let { mapOf("Mcp-Session-Id" to it) } ?: emptyMap())

    private suspend fun send(body: JSONObject, id: Int?): String = context.blockingIo {
        val response = HttpTransport.request(config.endpoint, "POST", headers(), body.toString(),
            context::registerResource, context::ensureActive) { connection ->
            if (connection.contentType.orEmpty().startsWith("text/event-stream")) readEvent(connection, id)
            else connection.inputStream.use { HttpTransport.readLimited(it, context::ensureActive) }
        }
        if (response.status in setOf(401, 403)) throw SecurityException("MCP 请求权限不足: HTTP ${response.status}")
        require(response.status in 200..299) { "MCP HTTP 请求失败: HTTP ${response.status}" }
        response.headers.entries.firstOrNull { it.key.equals("Mcp-Session-Id", true) }?.value?.firstOrNull()?.let {
            require(it.length in 1..1024 && it.all { char -> char.code in 33..126 })
            session = it
        }
        response.body
    }

    /** 收到当前请求的响应即退出，避免等待长期保持的 SSE 连接关闭。 */
    private fun readEvent(connection: HttpURLConnection, id: Int?): String {
        require(id != null) { "通知不应返回事件流" }
        var result: String? = null
        SseReader.read(connection.inputStream, context::ensureActive, maxCharacters = 1_000_000,
            maxEventCharacters = 1_000_000) { text ->
            val message = JSONObject(text)
            if (message.has("method") && message.has("id")) throw IllegalArgumentException("不支持服务端请求")
            if (message.optString("method") == "notifications/progress") {
                val params = message.optJSONObject("params")
                if (progressToken != null && params != null && params.optString("progressToken") == progressToken) {
                    val value = params.optDouble("progress", Double.NaN)
                    val total = params.optDouble("total", Double.NaN)
                    if (value.isFinite() && value > lastProgress && value >= 0 && value < Long.MAX_VALUE / 1000.0 &&
                        (!total.isFinite() || total > 0 && total < Long.MAX_VALUE / 1000.0)) {
                        lastProgress = value
                        context.reportProgress(ToolProgress(ToolProgressStep.EXECUTING, (value * 1000).toLong(),
                            total.takeIf { it.isFinite() }?.let { (it * 1000).toLong().coerceAtLeast(1) }))
                    }
                }
            }
            if (message.opt("id")?.toString() == id.toString()) { result = text; false } else true
        }
        return result ?: throw IllegalArgumentException("MCP 未返回对应请求的响应")
    }
}
