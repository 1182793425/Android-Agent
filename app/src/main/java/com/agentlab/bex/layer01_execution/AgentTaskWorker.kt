package com.agentlab.bex.layer01_execution

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.flow.first

/** WorkManager恢复已排队任务；运行中断的任务交给协调器标记，禁止盲目重试。 */
class AgentTaskWorker(context: Context, parameters: WorkerParameters) :
    CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val app = applicationContext as BexApplication
        app.runtime.state.first { it.ready }
        val id = inputData.getString("task_id") ?: return Result.failure()
        val success = app.tasks.run(id)
        try {
            val raw = app.records.get("tasks", id)
            if (raw != null) {
                val task = org.json.JSONObject(raw)
                if (task.optString("status") in setOf("COMPLETED", "FAILED", "INTERRUPTED"))
                    app.notifications.show(
                        task.getString("conversation"),
                        id,
                        applicationContext.getString(
                            if (success) com.agentlab.bex.R.string.task_finished
                            else com.agentlab.bex.R.string.task_attention
                        ),
                        applicationContext.getString(com.agentlab.bex.R.string.task_result_hint),
                        false,
                    )
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            com.agentlab.bex.layer06_common.model.ExecutionLog.record(
                stage = "task-notification",
                outcome = "FAILED",
                error = e,
            )
        }
        return if (success) Result.success() else Result.failure()
    }
}
