package com.agentlab.bex.layer01_execution

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.agentlab.bex.R
import com.agentlab.bex.layer04_agent.AgentScheduler
import com.agentlab.bex.layer05_common.methods.ChatInputRules
import com.agentlab.bex.layer05_common.model.AgentReply
import com.agentlab.bex.layer05_common.model.ChatRole
import com.agentlab.bex.layer05_common.model.ExecutionSnapshot
import com.agentlab.bex.layer05_common.model.TaskStatus
import com.agentlab.bex.layer07_storage.ChatStorage
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.Executors
import java.util.concurrent.Future

/** App-scoped dispatcher shared by UI, workers, receivers, and other approved entry points. */
class ExecutionRuntime(
    context: Context,
    private val storage: ChatStorage,
    private val agentScheduler: AgentScheduler,
) {
    private val appContext = context.applicationContext
    private val worker = Executors.newSingleThreadExecutor { task ->
        Thread(task, "bex-execution").apply { isDaemon = true }
    }
    private val mainHandler = Handler(Looper.getMainLooper())
    private val observers = CopyOnWriteArraySet<(ExecutionSnapshot) -> Unit>()

    init {
        worker.execute { storage.markUnfinishedTasksFailed() }
    }

    fun observe(observer: (ExecutionSnapshot) -> Unit) {
        observers.add(observer)
        worker.execute(::publishSnapshot)
    }

    fun removeObserver(observer: (ExecutionSnapshot) -> Unit) {
        observers.remove(observer)
    }

    fun dispatch(command: SubmitAgentMessage): Future<TaskStatus?> =
        worker.submit<TaskStatus?> { execute(command) }

    private fun execute(command: SubmitAgentMessage): TaskStatus? {
        val text = ChatInputRules.clean(command.text) ?: return null
        val taskId = storage.createTask(command.source, text)
        publishSnapshot()
        storage.setTaskStatus(taskId, TaskStatus.RUNNING)
        publishSnapshot()

        val finalStatus = try {
            storage.addMessage(ChatRole.USER, text)
            val reply = formatReply(agentScheduler.respond(text))
            storage.addMessage(ChatRole.AGENT, reply)
            storage.setTaskStatus(taskId, TaskStatus.SUCCEEDED)
            TaskStatus.SUCCEEDED
        } catch (error: Exception) {
            storage.setTaskStatus(taskId, TaskStatus.FAILED, error.javaClass.simpleName)
            storage.addMessage(
                ChatRole.AGENT,
                appContext.getString(R.string.agent_execution_failed),
            )
            TaskStatus.FAILED
        }

        publishSnapshot()
        return finalStatus
    }

    private fun formatReply(reply: AgentReply): String = when (reply) {
        AgentReply.Demo -> appContext.getString(R.string.agent_demo_reply)
        is AgentReply.DeviceInfoResult -> appContext.getString(
            R.string.agent_device_info_reply,
            reply.info.manufacturer,
            reply.info.model,
            reply.info.androidVersion,
            reply.info.apiLevel,
        )
    }

    private fun publishSnapshot() {
        val snapshot = ExecutionSnapshot(
            messages = storage.loadMessages(),
            latestTask = storage.loadLatestTask(),
        )
        mainHandler.post {
            observers.forEach { observer ->
                if (observers.contains(observer)) observer(snapshot)
            }
        }
    }
}
