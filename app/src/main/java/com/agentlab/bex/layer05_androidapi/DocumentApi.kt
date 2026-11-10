package com.agentlab.bex.layer05_androidapi

import android.content.Context
import android.net.Uri
import com.agentlab.bex.layer06_common.model.DocumentActions
import java.io.File
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

/** 所有路径均解析到当前会话工作区，导入文件复制后再供模型使用。 */
class DocumentApi(private val context: Context) : DocumentActions {
    fun resolve(id: String, path: String): File {
        require(id.matches(Regex("[a-zA-Z0-9-]{1,80}")))
        val base = File(context.filesDir.canonicalFile, "workspaces")
        require(base.canonicalFile == base) { "WORKSPACE_ACCESS_DENIED" }
        val root = File(base, id)
        require(root.canonicalFile == root) { "WORKSPACE_ACCESS_DENIED" }
        require(root.isDirectory || root.mkdirs()) { "WORKSPACE_UNAVAILABLE" }
        require(!File(path).isAbsolute && !path.contains("://") && path.length <= 2048)
        val file = File(root, path).canonicalFile
        require(file == root || file.path.startsWith(root.path + File.separator)) {
            "WORKSPACE_ACCESS_DENIED"
        }
        return file
    }

    suspend fun import(id: String, uri: Uri): String =
        withContext(Dispatchers.IO) {
            require(uri.scheme == "content" && uri.authority != context.packageName + ".files") {
                "ATTACHMENT_URI_NOT_ALLOWED"
            }
            val name =
                context.contentResolver
                    .query(
                        uri,
                        arrayOf(android.provider.OpenableColumns.DISPLAY_NAME),
                        null,
                        null,
                        null,
                    )
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
                    .orEmpty()
                    .replace(Regex("[^\\p{L}\\p{N}._-]"), "_")
                    .take(120)
                    .ifBlank { "attachment" }
            val path = "imports/" + java.util.UUID.randomUUID().toString() + "-" + name
            val file = resolve(id, path)
            file.parentFile?.mkdirs()
            try {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    file.outputStream().use { output ->
                        val buffer = ByteArray(8192)
                        var total = 0L
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val n = input.read(buffer)
                            if (n < 0) break
                            total += n
                            require(total <= 30L * 1024 * 1024) { "ATTACHMENT_TOO_LARGE" }
                            output.write(buffer, 0, n)
                        }
                    }
                } ?: error("ATTACHMENT_UNREADABLE")
            } catch (e: Throwable) {
                file.delete()
                throw e
            }
            path
        }

    override suspend fun list(conversationId: String, path: String): String =
        withContext(Dispatchers.IO) {
            val files =
                requireNotNull(resolve(conversationId, path).listFiles()) { "NOT_A_DIRECTORY" }
                    .sortedBy { it.name }
            JSONObject()
                .put(
                    "files",
                    JSONArray().apply {
                        files.take(200).forEach { file ->
                            put(
                                JSONObject()
                                    .put("name", file.name)
                                    .put("directory", file.isDirectory)
                                    .put("size", file.length())
                            )
                        }
                    },
                )
                .put("truncated", files.size > 200)
                .toString()
        }

    override suspend fun read(conversationId: String, path: String): String =
        withContext(Dispatchers.IO) {
            val file = resolve(conversationId, path)
            require(file.length() <= 120_000) { "TEXT_TOO_LARGE" }
            file.readText()
        }

    override suspend fun write(conversationId: String, path: String, text: String): String =
        withContext(Dispatchers.IO) {
            val file = resolve(conversationId, path)
            require(text.length <= 100_000 && file != resolve(conversationId, ""))
            file.parentFile?.mkdirs()
            val temporary = File(file.parentFile, "." + java.util.UUID.randomUUID().toString())
            try {
                temporary.writeText(text)
                currentCoroutineContext().ensureActive()
                check(temporary.renameTo(file))
            } finally {
                temporary.delete()
            }
            JSONObject().put("path", path).put("saved", true).toString()
        }

    override suspend fun directory(conversationId: String, path: String): String =
        withContext(Dispatchers.IO) {
            val file = resolve(conversationId, path)
            check(file.isDirectory || file.mkdirs())
            JSONObject().put("path", path).put("created", true).toString()
        }

    override suspend fun copy(conversationId: String, path: String, destination: String): String =
        withContext(Dispatchers.IO) {
            val from = resolve(conversationId, path)
            val to = resolve(conversationId, destination)
            require(from.isFile && from.length() <= 30L * 1024 * 1024 && !to.exists())
            to.parentFile?.mkdirs()
            from.copyTo(to)
            JSONObject().put("path", destination).put("copied", true).toString()
        }

    override suspend fun move(conversationId: String, path: String, destination: String): String =
        withContext(Dispatchers.IO) {
            val from = resolve(conversationId, path)
            val to = resolve(conversationId, destination)
            require(from != resolve(conversationId, "") && !to.exists())
            to.parentFile?.mkdirs()
            check(from.renameTo(to))
            JSONObject().put("path", destination).put("moved", true).toString()
        }

    override suspend fun delete(conversationId: String, path: String): String =
        withContext(Dispatchers.IO) {
            val file = resolve(conversationId, path)
            require(file != resolve(conversationId, "") && file.exists())
            check(file.delete()) { "DELETE_FAILED_OR_DIRECTORY_NOT_EMPTY" }
            JSONObject().put("path", path).put("deleted", true).toString()
        }
}
