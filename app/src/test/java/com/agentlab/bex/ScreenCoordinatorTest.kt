package com.agentlab.bex

import com.agentlab.bex.layer01_execution.ScreenCoordinator
import com.agentlab.bex.layer04_agent_tools.ToolRegistry
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.ClickScreenNode
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.TapScreen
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
        var accepted = true
        var emptyTree = false
        var rejection: String? = null
        var observations = 0
        var observationRejection: String? = null
        var failObservationAfterAction = false
        var listener: ((String, String, String) -> Unit)? = null

        override suspend fun status() = "{}"

        override suspend fun enableAccessibility() = "{}"

        override suspend fun authorizeShizuku() = "{}"

        override suspend fun observe(allowedPackages: Set<String>): ScreenObservation {
            observationRejection?.let { error(it) }
            if (failObservationAfterAction && actions > 0) error("SCREEN_UNREADABLE")
            val id = (++observations).toString()
            return ScreenObservation(
                id,
                packageName,
                "1",
                "fingerprint",
                if (emptyTree) """{"observation":"$id","nodes":[]}""" else
                    """{"observation":"$id","nodes":[{"id":"0","resource":"sample:id/field","class":"EditText"}]}""",
            )
        }

        override suspend fun act(observation: String, action: ScreenAction): String {
            rejection?.let { error(it) }
            actions++
            return JSONObject().put("accepted", accepted).put("verified", false).put("failed", !accepted).toString()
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
    fun endedPausedTaskRetainsFeedbackButDoesNotBlockNewTask() = runBlocking {
        val store = Store()
        val screen = ScreenCoordinator(Platform(), store, Dispatchers.Unconfined, loadDelayMillis = 0)
        val oldId = JSONObject(screen.begin("a", "old-turn", "old goal", "sample.app", false)).getString("task")
        screen.handoff("a", "User action required")
        rejects { screen.begin("a", "early-turn", "new goal", "sample.app", false) }
        screen.settle("a", "old-turn")
        assertFalse(JSONObject(screen.status()).getBoolean("device_lease_active"))
        assertEquals(ScreenTaskPhase.PAUSED, screen.state.value!!.phase)
        screen.begin("a", "new-turn", "new goal", "sample.app", false)
        screen.assertOwner("a", "new-turn")
        val old = JSONObject(store.values["screen-tasks" to oldId]!!)
        assertTrue(old.getBoolean("device_lease_released"))
        assertFalse(old.has("user_verified"))
        assertFalse(store.values.keys.any { it.first == "screen-experiences" })
        screen.settle("a", "old-turn")
        assertTrue(JSONObject(screen.status()).getBoolean("device_lease_active"))
        screen.stop()
    }

    @Test
    fun releasedFeedbackTaskDoesNotBlockNormalAppLaunch() = runBlocking {
        val screen = ScreenCoordinator(Platform(), Store(), Dispatchers.Unconfined)
        screen.begin("a", "old-turn", "old goal", "sample.app", false)
        screen.handoff("a", "User action required")
        screen.settle("a", "old-turn")
        var taskLaunch: Boolean? = null
        screen.openApp("b", "new-turn", "another.app") { taskLaunch = it }
        assertEquals(false, taskLaunch)
        assertEquals(ScreenTaskPhase.PAUSED, screen.state.value!!.phase)
        screen.stop()
    }

    @Test
    fun repeatedUnchangedUnreadableWaitsHandOverWithoutRepeatingSubmission() = runBlocking {
        val api = Platform()
        val screen = ScreenCoordinator(api, Store(), Dispatchers.Unconfined, loadDelayMillis = 0)
        screen.takeoverMessage = { "User action needed: $it" }
        screen.begin("a", "turn-a", "finish", "sample.app", false)
        val before = JSONObject(screen.observe("a")).getString("observation")
        api.emptyTree = true
        val first = JSONObject(screen.waitFor("a", before, "", 250, false))
        assertEquals("SCREEN_CONDITION_TIMEOUT", first.getString("error"))
        val second = JSONObject(screen.waitFor("a", first.getJSONObject("screen").getString("observation"), "", 250, false))
        assertEquals("WAITING_USER_TAKEOVER", second.getString("status"))
        assertFalse(second.getBoolean("verified"))
        assertTrue(second.getBoolean("do_not_repeat_previous_action"))
        assertEquals(ScreenTaskPhase.PAUSED, screen.state.value!!.phase)
        assertEquals(0, api.actions)
        screen.stop()
    }

    @Test
    fun rejectedNativeClickAutomaticallyAttachesRecoveryImageThroughRegistry() = runBlocking {
        val api = Platform()
        val screen = ScreenCoordinator(api, Store(), Dispatchers.Unconfined, loadDelayMillis = 0)
        screen.begin("a", "turn-a", "fill", "sample.app", false)
        val seen = JSONObject(screen.observe("a")).getString("observation")
        val registry = ToolRegistry(listOf(ClickScreenNode(screen), TapScreen(screen)), AiSettings(),
            conversationId = "a", turnId = "turn-a", authorize = { true })
        fun call(id: String, observation: String) = ToolCall(id, "click_screen_node",
            JSONObject().put("observation", observation).put("node", "0").toString())
        api.rejection = "NODE_CHANGED"
        val first = JSONObject(registry.execute(call("first", seen)))
        assertEquals("REOBSERVE_AFTER_LOAD", first.getString("recovery_strategy"))
        api.rejection = null
        api.accepted = false
        val secondCall = call("second", first.getJSONObject("screen").getString("observation"))
        val second = registry.execute(secondCall)
        val result = JSONObject(second)
        assertEquals("NODE_ACTION_NOT_ACCEPTED", result.getString("error"))
        assertFalse(result.getBoolean("action_executed"))
        assertTrue(result.getBoolean("recovery_image_attached"))
        assertTrue(registry.definitions.none { it.name == "click_screen_node" })
        val rejected = JSONObject(registry.execute(call("blocked", result.getJSONObject("screen").getString("observation"))))
        assertEquals("OPERATION_STRATEGY_CHANGED", rejected.getString("error"))
        assertFalse(rejected.getBoolean("action_executed"))
        assertEquals(1, api.actions)
        assertEquals("second", registry.takeVisionFrames().single().sourceCallId)
        api.accepted = true
        val tap = ToolCall("visual", "tap_screen", JSONObject()
            .put("observation", result.getJSONObject("screen").getString("observation"))
            .put("x", 10).put("y", 10).put("backend", "accessibility").toString())
        assertTrue(JSONObject(registry.execute(tap)).getBoolean("accepted"))
        assertTrue(registry.definitions.any { it.name == "click_screen_node" })
        assertTrue(registry.allowFailureRecovery(secondCall, second))
        assertFalse(registry.allowFailureRecovery(secondCall, second))
        screen.stop()
    }

    @Test
    fun missingNodesRefreshThenRequireScreenshotWithoutExecutingClicks() = runBlocking {
        val api = Platform()
        val screen = ScreenCoordinator(api, Store(), Dispatchers.Unconfined, loadDelayMillis = 0)
        screen.begin("a", "turn-a", "fill", "sample.app", false)
        val before = JSONObject(screen.observe("a")).getString("observation")
        val first = JSONObject(screen.act("a", before, ScreenAction("click", "missing")))
        assertEquals("REOBSERVE_AFTER_LOAD", first.getString("recovery_strategy"))
        val second = JSONObject(screen.act("a", first.getJSONObject("screen").getString("observation"), ScreenAction("click", "missing")))
        assertEquals("SCREENSHOT", second.getString("recovery_strategy"))
        assertFalse(second.getBoolean("action_executed"))
        assertEquals(0, api.actions)
        val rejected = JSONObject(screen.act("a", second.getJSONObject("screen").getString("observation"), ScreenAction("click", "0")))
        assertEquals("NODE_STRATEGY_REQUIRES_SCREENSHOT", rejected.getString("error"))
        assertEquals(0, api.actions)
        val imageObservation = rejected.getJSONObject("screen").getString("observation")
        screen.screenshot("a", imageObservation)
        screen.act("a", imageObservation, ScreenAction("tap", x = 10, y = 10))
        val next = JSONObject(screen.observe("a")).getString("observation")
        screen.act("a", next, ScreenAction("click", "0"))
        assertEquals(2, api.actions)
        screen.stop()
    }

    @Test
    fun observingBexReturnsOpenAppGuidanceAndCanRecover() = runBlocking {
        val api = Platform()
        val screen = ScreenCoordinator(api, Store(), Dispatchers.Unconfined)
        val begin = JSONObject(screen.begin("a", "turn-a", "search", "sample.app", false))
        assertFalse(begin.getBoolean("app_opened"))
        assertEquals("sample.app", begin.getJSONObject("next_action").getString("package_name"))
        api.observationRejection = "AGENT_WINDOW_REQUIRES_OPEN_APP"
        val result = JSONObject(screen.observe("a"))
        assertEquals("TASK_APP_NOT_FOREGROUND", result.getString("error"))
        assertFalse(result.getBoolean("permission_denied"))
        assertFalse(result.has("observation"))
        assertEquals("open_app", result.getJSONObject("next_action").getString("tool"))
        api.observationRejection = null
        val seen = JSONObject(screen.observe("a")).getString("observation")
        screen.act("a", seen, ScreenAction("click", "0"))
        assertEquals(1, api.actions)
        screen.stop()
    }

    @Test
    fun systemWindowDoesNotBecomeAutomaticOpenAppRecovery() = runBlocking {
        val api = Platform()
        val screen = ScreenCoordinator(api, Store(), Dispatchers.Unconfined)
        screen.begin("a", "turn-a", "search", "sample.app", false)
        api.observationRejection = "SYSTEM_WINDOW_REQUIRES_USER"
        try {
            screen.observe("a")
            fail("Must reject system window")
        } catch (e: IllegalStateException) {
            assertEquals("SYSTEM_WINDOW_REQUIRES_USER", e.message)
        }
        assertEquals(0, api.actions)
        screen.stop()
    }

    @Test
    fun finishedScreenTaskReturnsOnlyWhenOwnerTurnSettles() = runBlocking {
        val store = Store()
        val screen = ScreenCoordinator(Platform(), store, Dispatchers.Unconfined)
        var returns = 0
        screen.onReturnToApp = { _, _ -> returns++ }
        val taskId = JSONObject(screen.begin("a", "turn-a", "fill", "sample.app", false)).getString("task")
        screen.finish("a", "done")
        assertEquals(0, returns)
        screen.settle("a", "other-turn")
        assertEquals(0, returns)
        screen.settle("a", "turn-a")
        assertEquals(1, returns)
        assertEquals("done", JSONObject(store.values["screen-tasks" to taskId]!!).getString("summary"))
        screen.stop()
    }

    @Test
    fun takeoverDoesNotAutomaticallyReturnToApp() = runBlocking {
        val screen = ScreenCoordinator(Platform(), Store(), Dispatchers.Unconfined)
        var returns = 0
        screen.onReturnToApp = { _, _ -> returns++ }
        screen.begin("a", "turn-a", "fill", "sample.app", false)
        screen.pause()
        screen.abortTurn("a", "turn-a")
        screen.settle("a", "turn-a")
        assertEquals(0, returns)
        assertEquals(ScreenTaskPhase.PAUSED, screen.state.value!!.phase)
        screen.stop()
    }

    @Test
    fun textInputReturnsFreshObservationForNextClick() = runBlocking {
        val api = Platform()
        val screen = ScreenCoordinator(api, Store(), Dispatchers.Unconfined)
        screen.begin("a", "turn-a", "fill", "sample.app", false)
        val before = JSONObject(screen.observe("a")).getString("observation")
        val result = JSONObject(screen.act("a", before, ScreenAction("set_text", "0", "hello")))
        val after = result.getJSONObject("screen").getString("observation")
        assertNotEquals(before, after)
        rejects { screen.act("a", before, ScreenAction("click", "0")) }
        screen.act("a", after, ScreenAction("click", "0"))
        assertEquals(2, api.actions)
        screen.stop()
    }

    @Test
    fun failedPostInputObservationPreservesAcceptedInput() = runBlocking {
        val api = Platform()
        val screen = ScreenCoordinator(api, Store(), Dispatchers.Unconfined)
        screen.begin("a", "turn-a", "fill", "sample.app", false)
        val before = JSONObject(screen.observe("a")).getString("observation")
        api.failObservationAfterAction = true
        val result = JSONObject(screen.act("a", before, ScreenAction("set_text", "0", "hello")))
        assertTrue(result.getBoolean("accepted"))
        assertFalse(result.has("screen"))
        assertEquals("SCREEN_UNREADABLE", result.getString("observation_error"))
        assertEquals(1, api.actions)
        rejects { screen.act("a", before, ScreenAction("click", "0")) }
        screen.stop()
    }

    @Test
    fun cancelledTurnReleasesLeaseAndIgnoresOtherTurns() = runBlocking {
        val screen = ScreenCoordinator(Platform(), Store(), Dispatchers.Unconfined)
        screen.begin("a", "turn-a", "fill", "sample.app", false)
        screen.abortTurn("a", "old-turn")
        assertNotNull(screen.state.value)
        screen.onStop = { conversation, turn -> screen.abortTurn(conversation, turn) }
        screen.abortTurn("a", "turn-a")
        assertNull(screen.state.value)
        screen.begin("b", "turn-b", "next", "sample.app", false)
        screen.stop()
    }

    @Test
    fun settledTurnDoesNotBlockNewExplicitTask() = runBlocking {
        val screen = ScreenCoordinator(Platform(), Store(), Dispatchers.Unconfined)
        screen.begin("a", "turn-a", "fill", "sample.app", false)
        screen.settle("a", "turn-a")
        screen.begin("a", "turn-b", "next", "sample.app", false)
        screen.assertOwner("a", "turn-b")
        screen.abortTurn("a", "turn-a")
        assertEquals(ScreenTaskPhase.RUNNING, screen.state.value!!.phase)
        screen.stop()
    }

    @Test
    fun platformPreconditionFailureDoesNotReportUncertainSideEffect() = runBlocking {
        val api = Platform()
        val screen = ScreenCoordinator(api, Store(), Dispatchers.Unconfined)
        screen.begin("a", "turn-a", "fill", "sample.app", false)
        val seen = JSONObject(screen.observe("a")).getString("observation")
        api.rejection = "STALE_OBSERVATION"
        val recovery = JSONObject(screen.act("a", seen, ScreenAction("click", node = "0")))
        assertEquals("STALE_OBSERVATION", recovery.getString("error"))
        assertFalse(recovery.getBoolean("action_executed"))
        assertFalse(recovery.getBoolean("operation_may_have_executed"))
        assertTrue(recovery.has("screen"))
        assertEquals(0, api.actions)
        screen.stop()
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
