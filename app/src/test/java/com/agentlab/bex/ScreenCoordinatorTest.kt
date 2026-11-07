package com.agentlab.bex

import com.agentlab.bex.layer01_execution.ScreenCoordinator
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ScreenCoordinatorTest {
    private class Store : RecordRepository {
        var beforePut: suspend (String) -> Unit = {}
        val values = linkedMapOf<Pair<String, String>, String>()

        override suspend fun list(namespace: String) =
            values.filterKeys { it.first == namespace }.mapKeys { it.key.second }

        override suspend fun put(namespace: String, id: String, value: String) {
            beforePut(namespace)
            values[namespace to id] = value
        }

        override suspend fun delete(namespace: String, id: String) {
            values.remove(namespace to id)
        }

        override suspend fun compareAndSet(
            namespace: String,
            id: String,
            expected: String,
            replacement: String,
        ): Boolean {
            if (values[namespace to id] != expected) return false
            values[namespace to id] = replacement
            return true
        }
    }

    private class Platform : ScreenPlatform {
        var packageName = "sample.app"
        var actions = 0
        var observations = 0
        var listener: ((String, String, String) -> Unit)? = null

        override suspend fun status() = "{}"

        override suspend fun enableAccessibility() = "{}"

        override suspend fun authorizeShizuku() = "{}"

        override suspend fun observe(allowedPackages: Set<String>): ScreenObservation {
            val id = (++observations).toString()
            return ScreenObservation(
                id,
                packageName,
                "1",
                "fingerprint",
                """{"observation":"$id","nodes":[{"id":"0","resource":"sample:id/field","class":"EditText"}]}""",
            )
        }

        override suspend fun act(observation: String, action: ScreenAction): String {
            actions++
            return """{"accepted":true,"verified":false}"""
        }

        override suspend fun screenshot(observation: String) =
            VisionFrame("image/jpeg", "YQ==", "test")

        override fun invalidate() {}

        override fun onHumanEvent(listener: ((String, String, String) -> Unit)?) {
            this.listener = listener
        }
    }

    private suspend fun rejects(block: suspend () -> Unit) {
        try {
            block()
            fail("Must reject")
        } catch (_: IllegalStateException) {}
    }

    @Test
    fun screenLeaseSeparatesConversationsAndTurnsAndRejectsStaleActions() = runBlocking {
        val store = Store()
        val api = Platform()
        val screen = ScreenCoordinator(api, store, Dispatchers.Unconfined)
        screen.begin("a", "turn-a", "fill", "sample.app", true)
        rejects { screen.begin("b", "turn-b", "other", "sample.app", false) }
        rejects { screen.assertOwner("a", "turn-b") }
        rejects { screen.observe("b") }
        val seen = JSONObject(screen.observe("a")).getString("observation")
        screen.act("a", seen, ScreenAction("click", "0"))
        rejects { screen.act("a", seen, ScreenAction("click", "0")) }
        assertEquals(1, api.actions)
        assertFalse(screen.state.value!!.learn)
    }

    @Test
    fun takeoverInvalidatesObservationAndResumeMustBindANewTurn() = runBlocking {
        val store = Store()
        val api = Platform()
        val screen = ScreenCoordinator(api, store, Dispatchers.Unconfined)
        screen.begin("a", "turn-a", "fill", "sample.app", false)
        val seen = JSONObject(screen.observe("a")).getString("observation")
        screen.pause()
        rejects { screen.act("a", seen, ScreenAction("click", "0")) }
        screen.resume()
        screen.bindResumedTurn("a", "turn-new")
        rejects { screen.assertOwner("a", "turn-a") }
        screen.assertOwner("a", "turn-new")
        rejects { screen.act("a", seen, ScreenAction("click", "0")) }
        screen.settle("a", "turn-a")
        assertEquals(ScreenTaskPhase.RUNNING, screen.state.value!!.phase)
        screen.settle("a", "turn-new")
        assertEquals(ScreenTaskPhase.AWAITING_CONFIRMATION, screen.state.value!!.phase)
    }

    @Test
    fun onlyUserConfirmationCreatesExperienceAndInputTextIsExcluded() = runBlocking {
        val store = Store()
        val api = Platform()
        val screen = ScreenCoordinator(api, store, Dispatchers.Unconfined)
        screen.begin("a", "turn-a", "fill field", "sample.app", true)
        screen.setLearning(true)
        val seen = JSONObject(screen.observe("a")).getString("observation")
        screen.act("a", seen, ScreenAction("set_text", "0", "private-input-content"))
        screen.finish("a", "needs verification")
        assertTrue(store.list("screen-experiences").isEmpty())
        screen.confirm(true, true)
        assertEquals(1, store.list("screen-experiences").size)
        assertFalse(store.values.values.joinToString().contains("private-input-content"))
        assertNull(screen.state.value)
    }

    @Test
    fun restoreDoesNotReplayAndOutsideScopeCannotRemainAValidObservation() = runBlocking {
        val store = Store()
        val api = Platform()
        val screen = ScreenCoordinator(api, store, Dispatchers.Unconfined)
        screen.begin("a", "turn-a", "fill", "sample.app", false)
        screen.observe("a")
        api.packageName = "other.app"
        rejects { screen.observe("a") }
        rejects { screen.act("a", "1", ScreenAction("click", "0")) }
        val restored = ScreenCoordinator(api, store, Dispatchers.Unconfined)
        restored.recover()
        assertNull(restored.state.value)
        assertTrue(
            store.list("screen-tasks").values.all {
                JSONObject(it).getString("phase") == "INTERRUPTED"
            }
        )
        assertEquals(0, api.actions)
    }

    @Test
    fun openAppCannotSwitchAnotherTasksScreenAndOnlyAllowsTaskPackages() = runBlocking {
        val screen = ScreenCoordinator(Platform(), Store(), Dispatchers.Unconfined)
        screen.begin("a", "turn-a", "navigate", "sample.app", false)
        var launched = false
        rejects { screen.openApp("b", "turn-b", "sample.app") { launched = true } }
        rejects { screen.openApp("a", "turn-a", "outside.app") { launched = true } }
        assertFalse(launched)
        screen.openApp("a", "turn-a", "sample.app") { inTask ->
            assertTrue(inTask)
            launched = true
        }
        assertTrue(launched)
    }

    @Test
    fun takeoverDuringPersistencePreventsLateNativeDispatch() = runBlocking {
        val store = Store()
        val api = Platform()
        val screen = ScreenCoordinator(api, store, Dispatchers.Unconfined)
        screen.begin("a", "turn-a", "fill", "sample.app", false)
        val seen = JSONObject(screen.observe("a")).getString("observation")
        val entered = CompletableDeferred<Unit>()
        val pending = CompletableDeferred<Unit>()
        store.beforePut = { namespace ->
            if (namespace == "screen-tasks") {
                store.beforePut = {}
                entered.complete(Unit)
                pending.await()
            }
        }
        val job =
            launch(DeviceCallIdentity("a", "turn-a")) {
                screen.act("a", seen, ScreenAction("click", "0"))
            }
        entered.await()
        screen.pause()
        pending.complete(Unit)
        job.join()
        assertEquals(0, api.actions)
        assertEquals(ScreenTaskPhase.PAUSED, screen.state.value!!.phase)
    }
}
