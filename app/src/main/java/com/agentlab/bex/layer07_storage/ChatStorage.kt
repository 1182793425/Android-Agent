package com.agentlab.bex.layer07_storage

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONArray
import org.json.JSONObject

/** Canonical message payloads are chunked so web evidence cannot overflow a single CursorWindow row. */
class ChatStorage(context: Context) : SQLiteOpenHelper(context, "bex_conversations.db", null, 5) {
    override fun onCreate(db: SQLiteDatabase) {
        // Keep the old empty column to make the v1 migration explicit and transactional.
        db.execSQL("CREATE TABLE conversations (id TEXT PRIMARY KEY, position INTEGER NOT NULL, messages TEXT NOT NULL DEFAULT '[]')")
        createMessageTables(db)
        db.execSQL("ALTER TABLE conversations ADD COLUMN selection TEXT")
        db.execSQL("ALTER TABLE conversations ADD COLUMN title TEXT NOT NULL DEFAULT ''")
    }
    private fun createMessageTables(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE chat_messages (id TEXT PRIMARY KEY, conversation_id TEXT NOT NULL, position INTEGER NOT NULL, mutable INTEGER NOT NULL DEFAULT 0)")
        db.execSQL("CREATE INDEX chat_messages_order ON chat_messages(conversation_id, position)")
        db.execSQL("CREATE TABLE chat_message_chunks (message_id TEXT NOT NULL, part INTEGER NOT NULL, body TEXT NOT NULL, PRIMARY KEY(message_id, part))")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createMessageTables(db)
            // SQLite substr/length operate on Unicode characters, so even an oversized legacy
            // conversation is read in small rows without splitting surrogate pairs.
            db.rawQuery("SELECT id, length(messages) FROM conversations ORDER BY position", null).use { chats ->
                while (chats.moveToNext()) {
                    val id = chats.getString(0)
                    val length = chats.getInt(1)
                    val payload = buildString {
                        var offset = 1
                        while (offset <= length) {
                            db.rawQuery("SELECT substr(messages, ?, ?) FROM conversations WHERE id = ?",
                                arrayOf(offset.toString(), CHUNK_CHARACTERS.toString(), id)).use { chunk ->
                                check(chunk.moveToFirst())
                                append(chunk.getString(0))
                            }
                            offset += CHUNK_CHARACTERS
                        }
                    }
                    val messages = JSONArray(payload)
                    for (index in 0 until messages.length()) writeMessage(db, id, index, messages.getJSONObject(index))
                }
            }
            db.execSQL("UPDATE conversations SET messages = '[]'")
        }
        if (oldVersion < 3) db.execSQL("ALTER TABLE conversations ADD COLUMN selection TEXT")
        if (oldVersion in 2..4) db.execSQL("ALTER TABLE chat_messages ADD COLUMN mutable INTEGER NOT NULL DEFAULT 0")
        if (oldVersion < 4) db.execSQL("ALTER TABLE conversations ADD COLUMN title TEXT NOT NULL DEFAULT ''")
    }
    fun load(): List<Conversation> {
        val db = readableDatabase
        return db.rawQuery("SELECT id, selection, title FROM conversations ORDER BY position", null).use { chats ->
            buildList {
                while (chats.moveToNext()) {
                    val id = chats.getString(0)
                    val messages = db.rawQuery("SELECT id FROM chat_messages WHERE conversation_id = ? ORDER BY position", arrayOf(id)).use { records ->
                        buildList {
                            while (records.moveToNext()) {
                                val messageId = records.getString(0)
                                val payload = db.rawQuery("SELECT body FROM chat_message_chunks WHERE message_id = ? ORDER BY part", arrayOf(messageId)).use { chunks ->
                                    buildString { while (chunks.moveToNext()) append(chunks.getString(0)) }
                                }
                                check(payload.isNotEmpty())
                                add(decode(JSONObject(payload)))
                            }
                        }
                    }
                    val selection = chats.getString(1)?.let { raw ->
                        val json = JSONObject(raw)
                        ConversationSelection(json.optString("connectionId").takeIf { it.isNotBlank() },
                            json.optString("modelId"), runCatching { ThinkingEffort.valueOf(json.optString("thinking")) }.getOrDefault(ThinkingEffort.OFF))
                    }
                    add(Conversation(id, messages, selection, chats.getString(2).orEmpty()))
                }
            }
        }
    }
    private fun decode(item: JSONObject): ChatMessage = ChatMessage(
        item.getString("id"), ChatRole.valueOf(item.getString("role")), item.getString("text"),
        item.optString("provider").takeIf { it.isNotEmpty() }, item.optString("model").takeIf { it.isNotEmpty() },
        delivery = runCatching { MessageDelivery.valueOf(item.optString("delivery", "COMPLETE")) }.getOrDefault(MessageDelivery.COMPLETE).let { if (it == MessageDelivery.STREAMING) MessageDelivery.INTERRUPTED else it },
        cacheUsage = item.optJSONObject("cacheUsage")?.let {
            CacheUsage(it.optLong("inputTokens").coerceAtLeast(0), it.optLong("cachedTokens").coerceAtLeast(0),
                it.optInt("reportedRequests").coerceAtLeast(0), it.optInt("missingRequests").coerceAtLeast(0))
        } ?: CacheUsage(),
        contextReplacements = item.optInt("contextReplacements", 0).coerceAtLeast(0),
        createdAt = item.optLong("createdAt", 0L), webEvidence = ChatEvidenceJson.readWeb(item.optJSONArray("webEvidence")),
        toolExchanges = ChatEvidenceJson.readTrace(item.optJSONArray("toolExchanges")),
        reasoningText = item.optString("reasoningText").takeIf { it.isNotEmpty() },
        requestedModel = item.optString("requestedModel").takeIf { it.isNotEmpty() },
        toolExecutions = ToolExecutionJson.read(item.optJSONArray("toolExecutions")).map { if (item.optString("delivery", "COMPLETE") != "COMPLETE" && it.active) it.copy(phase = ToolExecutionPhase.CANCELLED) else it },
        trace = ConversationTraceJson.read(item.optJSONArray("trace")),
        systemPrompt = item.optJSONArray("systemPrompt")?.let { values -> (0 until values.length()).map { values.getString(it) } }.orEmpty(),
        durationMs = if (item.has("durationMs") && !item.isNull("durationMs")) item.optLong("durationMs").coerceAtLeast(0) else null,
        approvals = ApprovalJson.read(item.optJSONArray("approvals")),
    )
    private fun encode(message: ChatMessage): JSONObject = JSONObject().put("id", message.id).put("role", message.role.name)
        .put("cacheUsage", JSONObject().put("inputTokens", message.cacheUsage.inputTokens)
            .put("cachedTokens", message.cacheUsage.cachedTokens).put("reportedRequests", message.cacheUsage.reportedRequests)
            .put("missingRequests", message.cacheUsage.missingRequests))
        .put("contextReplacements", message.contextReplacements).put("delivery", message.delivery.name).put("createdAt", message.createdAt).put("text", message.text).put("provider", message.provider ?: "").put("model", message.model ?: "")
        .put("webEvidence", ChatEvidenceJson.writeWeb(message.webEvidence)).put("toolExchanges", ChatEvidenceJson.writeTrace(message.toolExchanges))
        .put("reasoningText", message.reasoningText ?: "").put("requestedModel", message.requestedModel ?: "")
        .put("toolExecutions", ToolExecutionJson.write(message.toolExecutions.map { if(message.delivery != MessageDelivery.COMPLETE && it.active) it.copy(phase = ToolExecutionPhase.CANCELLED) else it }))
        .put("systemPrompt", JSONArray(message.systemPrompt)).put("trace", ConversationTraceJson.write(message.trace)).put("durationMs", message.durationMs)
        .put("approvals", ApprovalJson.write(message.approvals))

    private fun writeMessage(db: SQLiteDatabase, conversationId: String, position: Int, item: JSONObject) {
        val id = item.getString("id")
        db.insertOrThrow("chat_messages", null, ContentValues().apply {
            put("id", id); put("conversation_id", conversationId); put("position", position); put("mutable", if (item.optString("delivery", "COMPLETE") == "COMPLETE") 0 else 1)
        })
        val payload = item.toString()
        var offset = 0
        var part = 0
        while (offset < payload.length) {
            var end = minOf(offset + CHUNK_CHARACTERS, payload.length)
            if (end < payload.length && Character.isHighSurrogate(payload[end - 1]) && Character.isLowSurrogate(payload[end])) end--
            db.insertOrThrow("chat_message_chunks", null, ContentValues().apply {
                put("message_id", id); put("part", part); put("body", payload.substring(offset, end))
            })
            offset = end; part++
        }
    }
    fun save(conversations: List<Conversation>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            // 完整消息保持不可变；检查点和中断消息允许以稳定 ID 更新为最终结果。
            val existing = db.rawQuery("SELECT id FROM chat_messages", null).use { cursor ->
                buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
            }
            val changing = db.rawQuery("SELECT id FROM chat_messages WHERE mutable = 1", null).use { cursor -> buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) } }
            val retained = conversations.flatMap { it.messages }.mapTo(hashSetOf()) { it.id }
            (existing - retained).forEach { id ->
                db.delete("chat_message_chunks", "message_id = ?", arrayOf(id))
                db.delete("chat_messages", "id = ?", arrayOf(id))
            }
            db.delete("conversations", null, null)
            conversations.forEachIndexed { position, chat ->
                db.insertOrThrow("conversations", null, ContentValues().apply {
                    put("id", chat.id); put("position", position); put("messages", "[]"); put("title", chat.title)
                    chat.selection?.let { put("selection", JSONObject().put("connectionId", it.connectionId ?: "")
                        .put("modelId", it.modelId).put("thinking", it.thinking.name).toString()) }
                })
                chat.messages.forEachIndexed { index, message ->
                    if (message.id in changing) {
                        db.delete("chat_message_chunks", "message_id = ?", arrayOf(message.id))
                        db.delete("chat_messages", "id = ?", arrayOf(message.id))
                    }
                    if (message.id !in existing || message.id in changing) writeMessage(db, chat.id, index, encode(message))
                }
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }
    private companion object { const val CHUNK_CHARACTERS = 32_768 }
}
