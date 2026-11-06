package com.agentlab.bex

import com.agentlab.bex.layer01_execution.TaskCoordinator
import com.agentlab.bex.layer03_agent.AgentGateway
import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class PersistentTaskTest {
    private class Store : RecordRepository {
        private val values = mutableMapOf<Pair<String, String>, String>()
        private val lock = Mutex()

        override suspend fun list(namespace: String) =
            lock.withLock { values.filterKeys { it.first == namespace }.mapKeys { it.key.second } }

        override suspend fun put(namespace: String, id: String, value: String) {
            lock.withLock { values[namespace to id] = value }
        }

        override suspend fun delete(namespace: String, id: String) {
            lock.withLock { values.remove(namespace to id) }
        }

        override suspend fun compareAndSet(
            namespace: String,
            id: String,
            expected: String,
            replacement: String,
        ) =
            lock.withLock {
                if (values[namespace to id] != expected) false
                else {
                    values[namespace to id] = replacement
                    true
                }
            }
    }

    private class Scheduler : TaskSchedulerActions {
        val queued = mutableListOf<String>()
        val cancelled = mutableListOf<String>()

        override suspend fun enqueue(id: String, delayMillis: Long) {
            queued.add(id)
        }

        override suspend fun cancel(id: String) {
            cancelled.add(id)
        }
    }

    private fun gateway(action: suspend () -> String): AgentGateway {
        val connection =
            object : AiConnection {
                override val protocol = ConversationProtocol.OPENAI_CHAT_COMPLETIONS

                override suspend fun complete(request: AiRequest) =
                    AiReply(action(), "test", "model")

                override suspend fun inspect(
                    profile: ModelProfile,
                    action: InspectionAction,
                    token: String,
                ) = ProfileInspection(token)
            }
        return AgentGateway(listOf(connection))
    }

    private val profile = ModelProfile(id = "model", model = "model", apiKey = "key")
    private val settings
        get() = AiSettings().selectProfile(listOf(profile), profile.id)

    @Test
    fun queuedTaskRunsOnceAndSavesResult() = runBlocking {
        val records = Store()
        val scheduler = Scheduler()
        var calls = 0
        val tasks =
            TaskCoordinator(
                records,
                scheduler,
                gateway {
                    calls++
                    "report"
                },
            ) {
                settings
            }
        val id = JSONObject(tasks.create("chat", "write a report", 0)).getString("id")
        assertEquals(listOf(id), scheduler.queued)
        assertTrue(tasks.run(id))
        assertFalse(tasks.run(id))
        assertEquals(1, calls)
        val saved = JSONObject(records.list("tasks").getValue(id))
        assertEquals("COMPLETED", saved.getString("status"))
        assertEquals("report", saved.getString("result"))
    }

    @Test
    fun lateResultCannotOverwriteCancellation() = runBlocking {
        val records = Store()
        val entered = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val tasks =
            TaskCoordinator(
                records,
                Scheduler(),
                gateway {
                    entered.complete(Unit)
                    finish.await()
                    "late"
                },
            ) {
                settings
            }
        val id = JSONObject(tasks.create("chat", "report", 0)).getString("id")
        val running = async { tasks.run(id) }
        withTimeout(5000) { entered.await() }
        tasks.cancel("chat", id)
        finish.complete(Unit)
        assertFalse(running.await())
        assertEquals(
            "CANCELLED",
            JSONObject(records.list("tasks").getValue(id)).getString("status"),
        )
    }

    @Test
    fun interruptedTaskIsNotReplayedAndOtherConversationCannotCancel() = runBlocking {
        val records = Store()
        val tasks =
            TaskCoordinator(records, Scheduler(), gateway { error("must not execute") }) {
                settings
            }
        val id = JSONObject(tasks.create("chat", "report", 0)).getString("id")
        try {
            tasks.cancel("other", id)
            fail("must reject foreign task")
        } catch (_: IllegalArgumentException) {}
        val record = JSONObject(records.list("tasks").getValue(id)).put("status", "RUNNING")
        records.put("tasks", id, record.toString())
        assertFalse(tasks.run(id))
        assertEquals(
            "INTERRUPTED",
            JSONObject(records.list("tasks").getValue(id)).getString("status"),
        )
    }

    @Test
    fun duplicateInProcessWorkerCannotInterruptActiveTask() = runBlocking {
        val records = Store()
        val entered = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        val tasks =
            TaskCoordinator(
                records,
                Scheduler(),
                gateway {
                    entered.complete(Unit)
                    finish.await()
                    "done"
                },
            ) {
                settings
            }
        val id = JSONObject(tasks.create("chat", "report", 0)).getString("id")
        val first = async { tasks.run(id) }
        withTimeout(5000) { entered.await() }
        assertFalse(tasks.run(id))
        assertEquals("RUNNING", JSONObject(records.list("tasks").getValue(id)).getString("status"))
        finish.complete(Unit)
        assertTrue(first.await())
    }
}
