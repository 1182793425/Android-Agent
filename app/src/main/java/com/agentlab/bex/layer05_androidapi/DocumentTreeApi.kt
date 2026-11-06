package com.agentlab.bex.layer05_androidapi

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

/** SAF目录授权绑定到发起会话，URI不会转成Shell文件路径。 */
class DocumentTreeApi(private val context: Context, private val records: RecordRepository) :
    DocumentTreeActions {
    suspend fun grant(conversation: String, uri: Uri) {
        require(uri.scheme == "content" && DocumentsContract.isTreeUri(uri))
        try {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        } catch (e: SecurityException) {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        }
        records.put("document-grants:$conversation", uri.toString(), uri.toString())
    }

    private suspend fun resolve(conversation: String, value: String, write: Boolean = false): Uri =
        withContext(Dispatchers.IO) {
            val uri = Uri.parse(value)
            require(uri.scheme == "content")
            val grants = records.list("document-grants:$conversation").values
            val permission = context.contentResolver.persistedUriPermissions
            val allowed =
                grants.any { rootString ->
                    val root = Uri.parse(rootString)
                    if (
                        permission.none {
                            it.uri == root &&
                                it.isReadPermission &&
                                (!write || it.isWritePermission)
                        }
                    )
                        false
                    else if (root == uri) true
                    else
                        runCatching {
                                val document =
                                    DocumentsContract.buildDocumentUriUsingTree(
                                        root,
                                        DocumentsContract.getTreeDocumentId(root),
                                    )
                                document == uri ||
                                    DocumentsContract.isChildDocument(
                                        context.contentResolver,
                                        document,
                                        uri,
                                    )
                            }
                            .getOrDefault(false)
                }
            require(allowed) { "DOCUMENT_ACCESS_DENIED: 请在当前会话授权目录，不能访问其他会话授权" }
            if (DocumentsContract.isTreeUri(uri) && !uri.pathSegments.contains("document"))
                DocumentsContract.buildDocumentUriUsingTree(
                    uri,
                    DocumentsContract.getTreeDocumentId(uri),
                )
            else uri
        }

    override suspend fun list(conversation: String, uri: String): String =
        withContext(Dispatchers.IO) {
            val document = resolve(conversation, uri)
            val children =
                DocumentsContract.buildChildDocumentsUriUsingTree(
                    document,
                    DocumentsContract.getDocumentId(document),
                )
            val array = JSONArray()
            var truncated = false
            context.contentResolver
                .query(
                    children,
                    arrayOf(
                        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                        DocumentsContract.Document.COLUMN_MIME_TYPE,
                    ),
                    null,
                    null,
                    null,
                )
                ?.use { cursor ->
                    while (cursor.moveToNext()) {
                        currentCoroutineContext().ensureActive()
                        if (array.length() >= 200) {
                            truncated = true
                            break
                        }
                        array.put(
                            JSONObject()
                                .put(
                                    "uri",
                                    DocumentsContract.buildDocumentUriUsingTree(
                                            document,
                                            cursor.getString(0),
                                        )
                                        .toString(),
                                )
                                .put("name", cursor.getString(1))
                                .put("mime", cursor.getString(2))
                        )
                    }
                } ?: error("DIRECTORY_QUERY_FAILED")
            JSONObject().put("documents", array).put("truncated", truncated).toString()
        }

    override suspend fun read(conversation: String, uri: String): String =
        withContext(Dispatchers.IO) {
            val document = resolve(conversation, uri)
            context.contentResolver.openInputStream(document)?.bufferedReader()?.use { reader ->
                val text = StringBuilder()
                val buffer = CharArray(4096)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val n = reader.read(buffer)
                    if (n < 0) break
                    require(text.length + n <= 120_000) { "TEXT_TOO_LARGE" }
                    text.append(buffer, 0, n)
                }
                text.toString()
            } ?: error("DOCUMENT_UNREADABLE")
        }

    override suspend fun write(conversation: String, uri: String, text: String): String =
        withContext(Dispatchers.IO) {
            val document = resolve(conversation, uri, true)
            require(text.length <= 100_000)
            currentCoroutineContext().ensureActive()
            context.contentResolver.openOutputStream(document, "wt")?.use {
                it.write(text.toByteArray())
            } ?: error("DOCUMENT_UNWRITABLE")
            JSONObject().put("saved", true).put("uri", uri).toString()
        }
}
