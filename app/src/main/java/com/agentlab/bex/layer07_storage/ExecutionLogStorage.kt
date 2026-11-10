package com.agentlab.bex.layer07_storage

import android.content.Context
import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel

/** 全局日志独立数据库，串行写入并限制保留数量；日志失败不影响任务执行。 */
class ExecutionLogStorage(context: Context) : SQLiteOpenHelper(context.applicationContext, "bex_execution_logs.db", null, 1) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE logs (id TEXT PRIMARY KEY, time INTEGER, conversation TEXT, turn TEXT, stage TEXT, outcome TEXT, location TEXT)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
    fun persist(entry: ExecutionLogEntry) {
        writableDatabase.insertWithOnConflict("logs", null, ContentValues().apply {
            put("id", entry.id); put("time", entry.time); put("conversation", entry.conversationId); put("turn", entry.turnId)
            put("stage", entry.stage); put("outcome", entry.outcome); put("location", entry.location)
        }, SQLiteDatabase.CONFLICT_IGNORE)
        writableDatabase.execSQL("DELETE FROM logs WHERE id NOT IN (SELECT id FROM logs ORDER BY time DESC LIMIT 1000)")
    }
    fun start() {
        val queue = Channel<ExecutionLogEntry>(256)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
        scope.launch {
            runCatching {
                readableDatabase.rawQuery("SELECT * FROM logs ORDER BY time", null).use { cursor ->
                    val entries = buildList { while (cursor.moveToNext()) add(ExecutionLogEntry(cursor.getString(0), cursor.getLong(1),
                        cursor.getString(2), cursor.getString(3), cursor.getString(4), cursor.getString(5), cursor.getString(6))) }
                    ExecutionLog.restore(entries)
                }
            }
            for (entry in queue) runCatching { persist(entry) }
        }
        ExecutionLog.attach { entry -> scope.launch { queue.send(entry) } }
    }
}
