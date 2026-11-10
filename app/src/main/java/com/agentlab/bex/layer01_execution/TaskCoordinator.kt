package com.agentlab.bex.layer01_execution

import com.agentlab.bex.layer03_agent.AgentGateway
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

/** 任务状态先持久化再调度；中断中的写操作不自动重放。 */
class TaskCoordinator(
    private val records: RecordRepository,
    private val scheduler: TaskSchedulerActions,
    private val gateway: AgentGateway,
    private val saveResult: (suspend (String, String, String) -> List<String>)? = null,
    private val settings: (String) -> AiSettings,
) : TaskActions {
    var onTurnSettled: suspend (String, String) -> Unit = { _, _ -> }
    suspend fun recoverQueued() {
        for ((id, raw) in records.list("tasks")) {
            val record = JSONObject(raw)
            if (record.optString("status") == "QUEUED") {
                try {
                    scheduler.enqueue(
                        id,
                        (record.optLong("not_before") - System.currentTimeMillis()).coerceAtLeast(0),
                    )
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    ExecutionLog.record(
                        record.optString("conversation"),
                        id,
                        "task-recovery",
                        "FAILED",
                        e,
                    )
                }
            } else if (record.optString("status") == "RUNNING" && !active.contains(id)) {
                records.compareAndSet(
                    "tasks",
                    id,
                    raw,
                    record
                        .put("status", "INTERRUPTED")
                        .put("note", "上次运行中断，需核对副作用，不自动重放。")
                        .toString(),
                )
            }
        }
    }

    override suspend fun create(
        conversation: String,
        question: String,
        delaySeconds: Long,
    ): String {
        require(question.isNotBlank() && question.length <= 8000 && delaySeconds in 0..2_592_000)
        val id = java.util.UUID.randomUUID().toString()
        val record =
            JSONObject()
                .put("id", id)
                .put("conversation", conversation)
                .put("question", question)
                .put("status", "QUEUED")
                .put("created", System.currentTimeMillis())
                .put("not_before", System.currentTimeMillis() + delaySeconds * 1000)
        currentCoroutineContext().ensureActive()
        withContext(NonCancellable + Dispatchers.IO) {
            records.put("tasks", id, record.toString())
            try {
                scheduler.enqueue(id, delaySeconds * 1000)
            } catch (e: Exception) {
                records.put("tasks", id, record.put("status", "FAILED_TO_SCHEDULE").toString())
                throw e
            }
        }
        return record.put("note", "非精确定时；后台写操作可能等待用户批准。任务中断不会自动重放写操作。").toString()
    }

    override suspend fun list(conversation: String): String =
        JSONObject()
            .put(
                "tasks",
                JSONArray().apply {
                    records
                        .list("tasks")
                        .values
                        .map(::JSONObject)
                        .filter { it.optString("conversation") == conversation }
                        .forEach { put(it) }
                },
            )
            .toString()

    override suspend fun cancel(conversation: String, id: String): String {
        val raw = records.get("tasks", id) ?: error("TASK_NOT_FOUND")
        val record = JSONObject(raw)
        require(record.getString("conversation") == conversation) { "TASK_ACCESS_DENIED" }
        require(record.getString("status") in setOf("QUEUED", "RUNNING")) {
            "TASK_ALREADY_FINISHED"
        }
        require(
            records.compareAndSet("tasks", id, raw, record.put("status", "CANCELLED").toString())
        ) {
            "TASK_CHANGED"
        }
        withContext(NonCancellable + Dispatchers.IO) { scheduler.cancel(id) }
        return JSONObject()
            .put("status", "CANCELLED")
            .put("note", "提交开始的外部写操作可能已执行，请核对结果。")
            .toString()
    }

    private val activeJobs = java.util.concurrent.ConcurrentHashMap<String, Job>()
    fun interruptRunning(id: String) { activeJobs[id]?.cancel() }
    private val active = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()

    suspend fun run(id: String): Boolean {
        if (!active.add(id)) return false
        currentCoroutineContext()[Job]?.let { activeJobs[id] = it }
        try {
            return execute(id)
        } finally {
            activeJobs.remove(id)
            active.remove(id)
        }
    }

    private suspend fun execute(id: String): Boolean {
        val raw = records.get("tasks", id) ?: return false
        val task = JSONObject(raw)
        if (task.getString("status") == "RUNNING") {
            records.compareAndSet(
                "tasks",
                id,
                raw,
                task.put("status", "INTERRUPTED").put("note", "任务中断，需用户核对后重新创建；未自动重试。").toString(),
            )
            return false
        }
        if (task.getString("status") != "QUEUED") return false
        val running = JSONObject(raw).put("status", "RUNNING").toString()
        if (!records.compareAndSet("tasks", id, raw, running)) return false
        try {
            val reply =
                gateway.reply(
                    listOf(ChatMessage(role = ChatRole.USER, text = task.getString("question"))),
                    settings(task.getString("conversation")),
                    messageId = id,
                    conversationId = task.getString("conversation"),
                )
            val files = saveResult?.invoke(task.getString("conversation"), id, reply.text).orEmpty()
            val done =
                JSONObject(running)
                    .put("status", "COMPLETED")
                    .put("result", reply.text.take(12_000))
                    .put("result_files", JSONArray(files))
                    .put("truncated", reply.text.length > 12_000)
                    .put("finished", System.currentTimeMillis())
                    .toString()
            return records.compareAndSet("tasks", id, running, done)
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                records.compareAndSet(
                    "tasks",
                    id,
                    running,
                    JSONObject(running).put("status", "INTERRUPTED").toString(),
                )
            }
            throw e
        } catch (e: Exception) {
            ExecutionLog.record(task.getString("conversation"), id, "persistent-task", "FAILED", e)
            records.compareAndSet(
                "tasks",
                id,
                running,
                JSONObject(running)
                    .put("status", "FAILED")
                    .put("error_type", e.javaClass.simpleName)
                    .toString(),
            )
            return false
        } finally {
            activeJobs.remove(id)
            withContext(NonCancellable) { try { onTurnSettled(task.getString("conversation"), id) } catch(e: Exception) { ExecutionLog.record(task.getString("conversation"), id, "task-settle", "FAILED", e) } }
        }
    }
}
