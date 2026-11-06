package com.agentlab.bex.layer01_execution

import android.content.Context
import com.agentlab.bex.layer06_common.model.ExecutionLog
import com.agentlab.bex.layer07_storage.ExecutionLogStorage

/** Activity 重建不会重复安装；保留系统异常处理链，不吞掉崩溃。 */
object GlobalLogging {
    private var installed = false
    @Synchronized fun initialize(context: Context) {
        if (installed) return
        installed = true
        val storage = ExecutionLogStorage(context.applicationContext)
        storage.start()
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                val entry = ExecutionLog.record(stage = "uncaught", outcome = "FAILED", error = error)
                storage.persist(entry)
            }
            previous?.uncaughtException(thread, error)
        }
        ExecutionLog.record(stage = "application", outcome = "STARTED")
    }
}
