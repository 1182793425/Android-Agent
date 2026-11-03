package com.agentlab.bex.layer07_storage

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.agentlab.bex.layer05_common.model.ChatMessage
import com.agentlab.bex.layer05_common.model.ChatRole
import com.agentlab.bex.layer05_common.model.ExecutionSource
import com.agentlab.bex.layer05_common.model.ExecutionTask
import com.agentlab.bex.layer05_common.model.TaskStatus

/** SQLite 本地保存聊天消息；数据库文件由 Android 放在应用私有目录。 */
class ChatStorage(context: Context) :
    SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_MESSAGES (
                $COLUMN_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_ROLE TEXT NOT NULL,
                $COLUMN_TEXT TEXT NOT NULL,
                $COLUMN_CREATED_AT INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        createTaskTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            createTaskTable(db)
        }
    }

    fun addMessage(role: ChatRole, text: String) {
        val values = ContentValues().apply {
            put(COLUMN_ROLE, role.name)
            put(COLUMN_TEXT, text)
            put(COLUMN_CREATED_AT, System.currentTimeMillis())
        }
        writableDatabase.insertOrThrow(TABLE_MESSAGES, null, values)
    }

    fun createTask(source: ExecutionSource, command: String): Long {
        val now = System.currentTimeMillis()
        val values = ContentValues().apply {
            put(COLUMN_TASK_SOURCE, source.name)
            put(COLUMN_TASK_COMMAND, command)
            put(COLUMN_TASK_STATUS, TaskStatus.PENDING.name)
            put(COLUMN_TASK_CREATED_AT, now)
            put(COLUMN_TASK_UPDATED_AT, now)
        }
        return writableDatabase.insertOrThrow(TABLE_TASKS, null, values)
    }

    fun setTaskStatus(taskId: Long, status: TaskStatus, errorSummary: String? = null) {
        val values = ContentValues().apply {
            put(COLUMN_TASK_STATUS, status.name)
            put(COLUMN_TASK_UPDATED_AT, System.currentTimeMillis())
            put(COLUMN_TASK_ERROR, errorSummary)
        }
        writableDatabase.update(
            TABLE_TASKS,
            values,
            "$COLUMN_TASK_ID = ?",
            arrayOf(taskId.toString()),
        )
    }

    fun markUnfinishedTasksFailed() {
        val values = ContentValues().apply {
            put(COLUMN_TASK_STATUS, TaskStatus.FAILED.name)
            put(COLUMN_TASK_UPDATED_AT, System.currentTimeMillis())
            put(COLUMN_TASK_ERROR, ERROR_PROCESS_RESTARTED)
        }
        writableDatabase.update(
            TABLE_TASKS,
            values,
            "$COLUMN_TASK_STATUS IN (?, ?)",
            arrayOf(TaskStatus.PENDING.name, TaskStatus.RUNNING.name),
        )
    }

    fun loadMessages(): List<ChatMessage> {
        val messages = mutableListOf<ChatMessage>()
        readableDatabase.query(
            TABLE_MESSAGES,
            arrayOf(COLUMN_ID, COLUMN_ROLE, COLUMN_TEXT, COLUMN_CREATED_AT),
            null,
            null,
            null,
            null,
            "$COLUMN_ID ASC",
        ).use { cursor ->
            while (cursor.moveToNext()) {
                messages += ChatMessage(
                    id = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_ID)),
                    role = ChatRole.valueOf(cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_ROLE))),
                    text = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TEXT)),
                    createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_CREATED_AT)),
                )
            }
        }
        return messages
    }

    fun loadLatestTask(): ExecutionTask? = readableDatabase.query(
        TABLE_TASKS,
        arrayOf(
            COLUMN_TASK_ID,
            COLUMN_TASK_SOURCE,
            COLUMN_TASK_COMMAND,
            COLUMN_TASK_STATUS,
            COLUMN_TASK_CREATED_AT,
            COLUMN_TASK_UPDATED_AT,
            COLUMN_TASK_ERROR,
        ),
        null,
        null,
        null,
        null,
        "$COLUMN_TASK_ID DESC",
        "1",
    ).use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        ExecutionTask(
            id = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_TASK_ID)),
            source = ExecutionSource.valueOf(
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TASK_SOURCE)),
            ),
            command = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TASK_COMMAND)),
            status = TaskStatus.valueOf(
                cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TASK_STATUS)),
            ),
            createdAt = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_TASK_CREATED_AT)),
            updatedAt = cursor.getLong(cursor.getColumnIndexOrThrow(COLUMN_TASK_UPDATED_AT)),
            errorSummary = cursor.getString(cursor.getColumnIndexOrThrow(COLUMN_TASK_ERROR)),
        )
    }

    private fun createTaskTable(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE $TABLE_TASKS (
                $COLUMN_TASK_ID INTEGER PRIMARY KEY AUTOINCREMENT,
                $COLUMN_TASK_SOURCE TEXT NOT NULL,
                $COLUMN_TASK_COMMAND TEXT NOT NULL,
                $COLUMN_TASK_STATUS TEXT NOT NULL,
                $COLUMN_TASK_CREATED_AT INTEGER NOT NULL,
                $COLUMN_TASK_UPDATED_AT INTEGER NOT NULL,
                $COLUMN_TASK_ERROR TEXT
            )
            """.trimIndent(),
        )
    }

    private companion object {
        const val DATABASE_NAME = "bex.db"
        const val DATABASE_VERSION = 2
        const val TABLE_MESSAGES = "chat_messages"
        const val TABLE_TASKS = "execution_tasks"
        const val COLUMN_ID = "id"
        const val COLUMN_ROLE = "role"
        const val COLUMN_TEXT = "text"
        const val COLUMN_CREATED_AT = "created_at"
        const val COLUMN_TASK_ID = "id"
        const val COLUMN_TASK_SOURCE = "source"
        const val COLUMN_TASK_COMMAND = "request_text"
        const val COLUMN_TASK_STATUS = "status"
        const val COLUMN_TASK_CREATED_AT = "created_at"
        const val COLUMN_TASK_UPDATED_AT = "updated_at"
        const val COLUMN_TASK_ERROR = "error_summary"
        const val ERROR_PROCESS_RESTARTED = "PROCESS_RESTARTED"
    }
}
