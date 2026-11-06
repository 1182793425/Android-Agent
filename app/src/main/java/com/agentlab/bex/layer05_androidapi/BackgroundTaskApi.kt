package com.agentlab.bex.layer05_androidapi

import android.content.Context
import androidx.work.*
import com.agentlab.bex.layer06_common.model.TaskSchedulerActions
import java.util.concurrent.TimeUnit

/** 系统调度只认识任务ID，不持有模型、凭据和工具业务。 */
class BackgroundTaskApi(context: Context, private val worker: Class<out ListenableWorker>) :
    TaskSchedulerActions {
    private val manager = WorkManager.getInstance(context)

    override suspend fun enqueue(id: String, delayMillis: Long) {
        val request =
            OneTimeWorkRequest.Builder(worker)
                .setInputData(Data.Builder().putString("task_id", id).build())
                .setInitialDelay(delayMillis, TimeUnit.MILLISECONDS)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .build()
        manager.enqueueUniqueWork("agent-task:$id", ExistingWorkPolicy.KEEP, request).result.get()
    }

    override suspend fun cancel(id: String) {
        manager.cancelUniqueWork("agent-task:$id").result.get()
    }
}
