package com.agentlab.bex.layer01_execution

import com.agentlab.bex.layer06_common.model.*
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.*

/** 一个设备只有一个屏幕任务；普通会话和不占屏幕的能力仍独立并行。 */
class ScreenCoordinator(
    private val platform: ScreenPlatform,
    private val records: RecordRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
) : ScreenActions {
    private val notices = MutableStateFlow<String?>(null)
    val notice = notices.asStateFlow()
    private val scope =
        CoroutineScope(
            SupervisorJob() +
                dispatcher +
                CoroutineExceptionHandler { _, error ->
                    notices.value = "STORAGE"
                    ExecutionLog.record(
                        stage = "screen-persistence",
                        outcome = "FAILED",
                        error = error,
                    )
                }
        )
    private val lock = Mutex()
    private val mutable = MutableStateFlow<ScreenTaskState?>(null)
    val state = mutable.asStateFlow()
    private var observation: ScreenObservation? = null
    private var actionJob: Job? = null
    private var deadlineJob: Job? = null
    private var startedElapsed = 0L
    private var ownerTurn: String? = null
    private var experienceId: String? = null
    private val audit = com.agentlab.bex.layer01_execution.screen.ScreenAuditTrail(records)
    private val experienceStore =
        com.agentlab.bex.layer01_execution.screen.ScreenExperienceStore(records)
    private var demonstrating = false
    private val humanJobs = java.util.concurrent.ConcurrentHashMap.newKeySet<Job>()

    private fun cancelHumanSamples() {
        humanJobs.forEach { it.cancel() }
        humanJobs.clear()
    }

    private var lastHumanDecision = ""
    private var lastHumanTime = 0L
    var onStop: (String, String) -> Unit = { _, _ -> }
    var onControls: (ScreenTaskState?) -> Unit = {}

    init {
        platform.onHumanEvent { packageName, kind, resource ->
            val task = mutable.value
            if (
                task != null &&
                    task.phase == ScreenTaskPhase.PAUSED &&
                    task.learn &&
                    demonstrating &&
                    actionJob == null
            ) {
                if (packageName !in task.packages) {
                    demonstrating = false
                    mutable.value = task.copy(demonstrationSuspended = true)
                    scope.launch {
                        event(task, "DEMONSTRATION_PAUSED_OUTSIDE_SCOPE", "human", "", "UNKNOWN")
                    }
                } else {
                    if (humanJobs.size >= 2 || audit.atCapacity(task.id)) return@onHumanEvent
                    val decision = kind + ":" + resource
                    val now = System.currentTimeMillis()
                    if (now - lastHumanTime in 0..99) return@onHumanEvent
                    if (
                        !(kind == "set_text" && decision == lastHumanDecision) &&
                            !(kind == "scroll" &&
                                decision == lastHumanDecision &&
                                now - lastHumanTime < 500)
                    ) {
                        lastHumanDecision = decision
                        lastHumanTime = now
                        val job =
                            scope.launch {
                                val captured =
                                    try {
                                        platform.observe(setOf(packageName))
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (_: Exception) {
                                        null
                                    }
                                val seen = captured?.takeIf { it.packageName == packageName }
                                if (
                                    mutable.value?.id == task.id &&
                                        mutable.value?.phase == ScreenTaskPhase.PAUSED &&
                                        mutable.value?.learn == true
                                )
                                    event(
                                        task,
                                        kind,
                                        "human",
                                        resource.take(200),
                                        "UNKNOWN",
                                        seen,
                                        packageName,
                                    )
                            }
                        humanJobs.add(job)
                        job.invokeOnCompletion { humanJobs.remove(job) }
                    }
                }
            }
        }
    }

    suspend fun recover() =
        withContext(dispatcher) {
            records.list("screen-tasks").forEach { (id, raw) ->
                val json = JSONObject(raw)
                if (
                    id != mutable.value?.id &&
                        json.optString("phase") in
                            setOf("RUNNING", "PAUSED", "AWAITING_CONFIRMATION")
                ) {
                    json.put("phase", "INTERRUPTED")
                    records.put("screen-tasks", id, json.toString())
                }
            }
            if (mutable.value == null) onControls(null)
        }

    override suspend fun assertOwner(conversation: String, turn: String) =
        withContext(dispatcher) {
            val task = checkNotNull(mutable.value) { "SCREEN_TASK_REQUIRED" }
            check(task.conversation == conversation && ownerTurn == turn) {
                "DEVICE_OWNED_BY_ANOTHER_TURN"
            }
        }

    suspend fun openApp(
        conversation: String?,
        turn: String?,
        packageName: String,
        launch: suspend (Boolean) -> Unit,
    ): Unit =
        withContext(dispatcher) {
            lock.withLock {
                val task = mutable.value
                if (task == null) {
                    launch(false)
                    return@withLock
                }
                check(task.conversation == conversation && ownerTurn == turn) {
                    "DEVICE_OWNED_BY_ANOTHER_TURN"
                }
                requireTask(task.conversation)
                check(packageName in task.packages) { "APP_OUTSIDE_TASK_SCOPE" }
                dispatch(task, "open_app", packageName, observation) {
                    launch(true)
                    JSONObject().put("accepted", true).put("verified", false).toString()
                }
                Unit
            }
        }

    suspend fun approvalFacts(conversation: String?, turn: String?, call: ToolCall): String? =
        withContext(dispatcher) {
            val task = mutable.value ?: return@withContext null
            if (task.conversation != conversation || ownerTurn != turn) return@withContext null
            val seen = observation
            val args = runCatching { JSONObject(call.arguments) }.getOrNull()
            val nodeId = args?.optString("node").orEmpty()
            val nodes = seen?.let { JSONObject(it.json).optJSONArray("nodes") }
            val target =
                nodes?.let {
                    (0 until it.length())
                        .map { index -> it.getJSONObject(index) }
                        .firstOrNull { node -> node.optString("id") == nodeId }
                }
            listOfNotNull(
                    seen?.packageName,
                    target?.optString("text")?.takeIf { it.isNotBlank() },
                    target?.optString("description")?.takeIf { it.isNotBlank() },
                    target?.optString("resource")?.takeIf { it.isNotBlank() },
                    task.goal,
                )
                .joinToString("\n")
        }

    override suspend fun status() = platform.status()

    override suspend fun enableAccessibility() = platform.enableAccessibility()

    override suspend fun authorizeShizuku() = platform.authorizeShizuku()

    override suspend fun begin(
        conversation: String,
        turn: String,
        goal: String,
        packages: String,
        learn: Boolean,
    ): String =
        withContext(dispatcher) {
            lock.withLock {
                check(mutable.value == null) { "DEVICE_BUSY_OR_TASK_REQUIRES_USER_RESOLUTION" }
                val targets =
                    packages.split(',').map { it.trim() }.filter { it.isNotBlank() }.toSet()
                require(
                    goal.isNotBlank() &&
                        goal.length <= 2000 &&
                        targets.size in 1..8 &&
                        targets.all {
                            it.matches(Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+"))
                        }
                ) {
                    "INVALID_TASK_SCOPE"
                }
                notices.value = null
                cancelHumanSamples()
                lastHumanDecision = ""
                lastHumanTime = 0
                startedElapsed = System.nanoTime()
                ownerTurn = turn
                val task =
                    ScreenTaskState(
                        UUID.randomUUID().toString(),
                        conversation,
                        goal,
                        targets,
                        false,
                    )
                records.put("screen-tasks", task.id, encode(task).put("turn", turn).toString())
                experienceId = null
                observation = null
                platform.invalidate()
                mutable.value = task
                deadlineJob?.cancel()
                deadlineJob =
                    scope.launch {
                        delay(900_000)
                        val current = mutable.value
                        if (current?.id == task.id) {
                            if (
                                current.phase in
                                    setOf(ScreenTaskPhase.RUNNING, ScreenTaskPhase.PAUSED)
                            ) {
                                notices.value = "TASK_BUDGET"
                                stop()
                            } else if (current.phase == ScreenTaskPhase.AWAITING_CONFIRMATION)
                                onStop(current.conversation, ownerTurn.orEmpty())
                        }
                    }
                onControls(task)
                JSONObject()
                    .put("task", task.id)
                    .put("status", "RUNNING")
                    .put("learning_enabled", task.learn)
                    .put(
                        "instruction",
                        "先观察，再按当前快照操作；同一设备只有一个屏幕任务，最终结果需要用户确认。单任务最多120个动作和15分钟，等待采用有界条件检测。",
                    )
                    .toString()
            }
        }

    private suspend fun requireTask(conversation: String, limits: Boolean = true): ScreenTaskState {
        val task = checkNotNull(mutable.value) { "SCREEN_TASK_REQUIRED" }
        currentCoroutineContext()[DeviceCallIdentity]?.let {
            check(it.conversation == conversation && it.turn == ownerTurn) {
                "DEVICE_OWNED_BY_ANOTHER_TURN"
            }
        }
        check(task.conversation == conversation) { "DEVICE_BUSY_OTHER_CONVERSATION" }
        check(task.phase == ScreenTaskPhase.RUNNING) {
            "SCREEN_TASK_PAUSED_OR_AWAITING_CONFIRMATION"
        }
        if (limits)
            check((System.nanoTime() - startedElapsed) / 1_000_000 in 0..900_000) {
                "SCREEN_TASK_BUDGET_EXHAUSTED_REPORT_OBSTACLE"
            }
        return task
    }

    private fun scoped(task: ScreenTaskState, result: ScreenObservation) {
        check(result.packageName in task.packages) { "FOREGROUND_OUTSIDE_TASK_SCOPE" }
    }

    override suspend fun extendScope(conversation: String, packages: String): String =
        withContext(dispatcher) {
            lock.withLock {
                val task = requireTask(conversation)
                val targets =
                    task.packages + packages.split(',').map { it.trim() }.filter { it.isNotBlank() }
                require(
                    targets.size in 1..8 &&
                        targets.all {
                            it.matches(Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+"))
                        }
                ) {
                    "INVALID_TASK_SCOPE"
                }
                val updated = task.copy(packages = targets)
                records.put("screen-tasks", task.id, encode(updated).toString())
                check(requireTask(conversation).id == task.id) { "SCREEN_TASK_CHANGED" }
                mutable.value = requireTask(conversation).copy(packages = targets)
                observation = null
                platform.invalidate()
                JSONObject()
                    .put("packages", JSONArray(targets.toList()))
                    .put("status", "SCOPE_EXTENDED_REOBSERVE")
                    .toString()
            }
        }

    override suspend fun observe(conversation: String): String =
        withContext(dispatcher) {
            lock.withLock {
                val task = requireTask(conversation)
                observation = null
                val result = platform.observe(task.packages)
                check(requireTask(conversation).id == task.id) { "SCREEN_TASK_CHANGED" }
                scoped(task, result)
                observation = result
                result.json
            }
        }

    override suspend fun screenshot(conversation: String, observation: String): VisionFrame =
        withContext(dispatcher) {
            lock.withLock {
                val task = requireTask(conversation)
                val seen = checkNotNull(this@ScreenCoordinator.observation) { "OBSERVE_FIRST" }
                scoped(task, seen)
                check(seen.id == observation) { "STALE_OBSERVATION" }
                platform.screenshot(observation)
            }
        }

    override suspend fun act(
        conversation: String,
        observation: String,
        action: ScreenAction,
    ): String =
        withContext(dispatcher) {
            lock.withLock {
                val task = requireTask(conversation)
                val seen = checkNotNull(this@ScreenCoordinator.observation) { "OBSERVE_FIRST" }
                scoped(task, seen)
                check(seen.id == observation) { "STALE_OBSERVATION" }
                val nodes = JSONObject(seen.json).getJSONArray("nodes")
                val target =
                    (0 until nodes.length())
                        .map { nodes.getJSONObject(it) }
                        .firstOrNull { it.optString("id") == action.node }
                val locator =
                    target
                        ?.let {
                            JSONObject()
                                .put("resource", it.optString("resource"))
                                .put("class", it.optString("class"))
                                .toString()
                        }
                        .orEmpty()
                dispatch(task, action.kind, locator, seen) { platform.act(observation, action) }
            }
        }

    private suspend fun dispatch(
        task: ScreenTaskState,
        kind: String,
        locator: String,
        seen: ScreenObservation?,
        execute: suspend () -> String,
    ): String {
        check(task.steps < 120) { "SCREEN_ACTION_BUDGET_EXHAUSTED_REPORT_OBSTACLE" }
        val next = task.copy(steps = task.steps + 1)
        var dispatched = false
        var result: String? = null
        actionJob = currentCoroutineContext()[Job]
        try {
            records.put("screen-tasks", task.id, encode(next).toString())
            check(requireTask(task.conversation).id == task.id) { "SCREEN_TASK_CHANGED" }
            mutable.value = requireTask(task.conversation).copy(steps = next.steps)
            event(next, kind, "agent", locator, "INTENDED", seen)
            currentCoroutineContext().ensureActive()
            check(requireTask(task.conversation).id == task.id) { "SCREEN_TASK_CHANGED" }
            dispatched = true
            result = execute()
            val json = JSONObject(result)
            event(
                next,
                kind,
                "agent",
                locator,
                if (json.optBoolean("verified")) "VERIFIED"
                else if (json.optBoolean("failed")) "FAILED" else "UNKNOWN",
                seen,
            )
            return result
        } catch (e: CancellationException) {
            withContext(NonCancellable) {
                try {
                    event(
                        next,
                        kind,
                        "agent",
                        locator,
                        if (dispatched) "UNKNOWN" else "NOT_EXECUTED",
                        seen,
                    )
                } catch (error: Exception) {
                    ExecutionLog.record(
                        task.conversation,
                        stage = "screen-audit",
                        outcome = "FAILED",
                        error = error,
                    )
                }
            }
            throw e
        } catch (e: Exception) {
            try {
                event(
                    next,
                    kind,
                    "agent",
                    locator,
                    if (dispatched) "UNKNOWN" else "NOT_EXECUTED",
                    seen,
                )
            } catch (error: Exception) {
                ExecutionLog.record(
                    task.conversation,
                    stage = "screen-audit",
                    outcome = "FAILED",
                    error = error,
                )
            }
            if (!dispatched) throw e
            throw OperationUncertainException(result, e)
        } finally {
            actionJob = null
            observation = null
            platform.invalidate()
        }
    }

    override suspend fun waitFor(
        conversation: String,
        observation: String,
        text: String,
        timeout: Long,
        actionable: Boolean,
    ): String =
        withContext(dispatcher) {
            require(timeout in 250..20_000 && text.length <= 160)
            val before = checkNotNull(this@ScreenCoordinator.observation) { "OBSERVE_FIRST" }
            check(before.id == observation) { "STALE_OBSERVATION" }
            val deadline = (System.nanoTime() / 1_000_000) + timeout
            var latest: ScreenObservation
            do {
                val task = requireTask(conversation)
                latest = platform.observe(task.packages)
                scoped(task, latest)
                this@ScreenCoordinator.observation = latest
                check(requireTask(conversation).id == task.id) { "SCREEN_TASK_CHANGED" }
                val matched = withContext(Dispatchers.Default) { if(text.isBlank()) latest.fingerprint != before.fingerprint else matchesVisibleText(latest, text, actionable) }
                check(requireTask(conversation).id == task.id) { "SCREEN_TASK_CHANGED" }
                if (matched && (System.nanoTime() / 1_000_000) <= deadline) {
                    event(
                        task,
                        if (text.isBlank()) "wait_for_change" else "wait_for_text_parameter",
                        "agent",
                        "",
                        "VERIFIED",
                        latest,
                    )
                    return@withContext JSONObject()
                        .put("matched", true)
                        .put("verified", true)
                        .put("screen", JSONObject(latest.json))
                        .toString()
                }
                delay(250)
            } while ((System.nanoTime() / 1_000_000) < deadline)
            JSONObject()
                .put("matched", false)
                .put("verified", false)
                .put("failed", true)
                .put("error", "SCREEN_CONDITION_TIMEOUT")
                .put("screen", JSONObject(latest.json))
                .toString()
        }

    private fun matchesVisibleText(seen: ScreenObservation, text: String, actionable: Boolean): Boolean {
        val array = JSONObject(seen.json).getJSONArray("nodes")
        val nodes = (0 until array.length()).map { array.getJSONObject(it) }
        val indexed = nodes.associateBy { it.optString("id") }
        return nodes.any { node ->
            if(!node.optString("text").contains(text) && !node.optString("description").contains(text)) return@any false
            if(!actionable) return@any true
            if(!node.optBoolean("enabled")) return@any false
            var id = node.optString("id")
            while(id.isNotBlank()) {
                val candidate = indexed[id]
                if(candidate != null && (candidate.optBoolean("clickable") || candidate.optBoolean("editable"))) return@any candidate.optBoolean("enabled")
                val separator = id.lastIndexOf('/'); if(separator < 0) break
                id = id.substring(0, separator)
            }
            false
        }
    }

    override suspend fun handoff(conversation: String, reason: String): String =
        withContext(dispatcher) {
            val task = requireTask(conversation)
            require(reason.length <= 1000)
            observation = null
            platform.invalidate()
            demonstrating = task.learn
            mutable.value =
                task.copy(phase = ScreenTaskPhase.PAUSED, demonstrationSuspended = false)
            saveCurrent()
            onControls(mutable.value)
            JSONObject()
                .put("status", "WAITING_USER_TAKEOVER")
                .put("reason", reason)
                .put("verified", false)
                .toString()
        }

    fun setLearning(enabled: Boolean) {
        val task = mutable.value ?: return
        mutable.value = task.copy(learn = enabled, demonstrationSuspended = false)
        demonstrating = enabled && task.phase == ScreenTaskPhase.PAUSED
        scope.launch { saveCurrent() }
    }

    override suspend fun finish(conversation: String, summary: String): String =
        withContext(dispatcher) {
            lock.withLock {
                val task = requireTask(conversation, false)
                require(summary.length <= 2000)
                records.put(
                    "screen-tasks",
                    task.id,
                    encode(task.copy(phase = ScreenTaskPhase.AWAITING_CONFIRMATION))
                        .put("summary", summary)
                        .toString(),
                )
                mutable.value = task.copy(phase = ScreenTaskPhase.AWAITING_CONFIRMATION)
                platform.invalidate()
                onControls(mutable.value)
                JSONObject()
                    .put("status", "AWAITING_USER_VERIFICATION")
                    .put("verified", false)
                    .toString()
            }
        }

    fun pause() {
        val task = mutable.value ?: return
        actionJob?.cancel()
        onStop(task.conversation, ownerTurn.orEmpty())
        platform.invalidate()
        demonstrating = task.learn
        mutable.value = task.copy(phase = ScreenTaskPhase.PAUSED)
        onControls(mutable.value)
        scope.launch { saveCurrent() }
    }

    suspend fun resume(): ScreenTaskState? =
        withContext(dispatcher) {
            lock.withLock {
                val task = mutable.value ?: return@withLock null
                check(
                    task.phase in
                        setOf(ScreenTaskPhase.PAUSED, ScreenTaskPhase.AWAITING_CONFIRMATION)
                ) {
                    "TASK_NOT_PAUSED"
                }
                if ((System.nanoTime() - startedElapsed) / 1_000_000 !in 0..900_000) {
                    notices.value = "TASK_BUDGET"
                    error("SCREEN_TASK_BUDGET_EXHAUSTED")
                }
                demonstrating = false
                cancelHumanSamples()
                ownerTurn = null
                observation = null
                platform.invalidate()
                task.copy(phase = ScreenTaskPhase.RUNNING, demonstrationSuspended = false).also {
                    mutable.value = it
                    saveCurrent()
                    onControls(it)
                }
            }
        }

    fun stop() {
        val task = mutable.value ?: return
        deadlineJob?.cancel()
        deadlineJob = null
        cancelHumanSamples()
        actionJob?.cancel()
        onStop(task.conversation, ownerTurn.orEmpty())
        demonstrating = false
        platform.invalidate()
        mutable.value = null
        onControls(null)
        scope.launch {
            records.put(
                "screen-tasks",
                task.id,
                encode(task.copy(phase = ScreenTaskPhase.INTERRUPTED)).toString(),
            )
        }
    }

    suspend fun confirm(success: Boolean, learn: Boolean) =
        withContext(dispatcher) {
            lock.withLock {
                val task = mutable.value ?: return@withLock
                check(
                    task.phase in
                        setOf(ScreenTaskPhase.AWAITING_CONFIRMATION, ScreenTaskPhase.PAUSED)
                ) {
                    "PAUSE_BEFORE_CONFIRMING"
                }
                demonstrating = false
                onStop(task.conversation, ownerTurn.orEmpty())
                val finished =
                    task.copy(
                        phase =
                            if (success) ScreenTaskPhase.COMPLETED else ScreenTaskPhase.INTERRUPTED
                    )
                records.put(
                    "screen-tasks",
                    task.id,
                    encode(finished).put("user_verified", success).toString(),
                )
                deadlineJob?.cancel()
                deadlineJob = null
                scope.coroutineContext[Job]?.children?.toList()?.forEach { it.join() }
                if (learn && task.learn) {
                    try {
                        val source =
                            experienceStore.save(finished, success, !audit.atCapacity(task.id))
                        experienceId?.let { experienceStore.feedback(it, success, source) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        notices.value = "EXPERIENCE_SAVE_FAILED"
                        ExecutionLog.record(
                            task.conversation,
                            stage = "screen-experience-save",
                            outcome = "FAILED",
                            error = e,
                        )
                    }
                }
                experienceId = null
                mutable.value = null
                observation = null
                platform.invalidate()
                onControls(null)
            }
        }

    fun bindResumedTurn(conversation: String, turn: String) {
        if (
            mutable.value?.conversation == conversation &&
                mutable.value?.phase == ScreenTaskPhase.RUNNING &&
                ownerTurn == null
        )
            ownerTurn = turn
    }

    suspend fun settle(conversation: String, turn: String) =
        withContext(dispatcher) {
            val task = mutable.value ?: return@withContext
            if (
                task.conversation == conversation &&
                    ownerTurn == turn &&
                    task.phase == ScreenTaskPhase.RUNNING
            ) {
                mutable.value = task.copy(phase = ScreenTaskPhase.AWAITING_CONFIRMATION)
                saveCurrent()
                onControls(mutable.value)
            }
        }

    private suspend fun saveCurrent() {
        mutable.value?.let { records.put("screen-tasks", it.id, encode(it).toString()) }
    }

    private fun encode(task: ScreenTaskState) =
        JSONObject()
            .put("id", task.id)
            .put("turn", ownerTurn)
            .put("conversation", task.conversation)
            .put("goal", task.goal)
            .put("packages", JSONArray(task.packages.toList()))
            .put("learn", task.learn)
            .put("phase", task.phase.name)
            .put("steps", task.steps)
            .put("started_at", task.startedAt)

    private suspend fun event(
        task: ScreenTaskState,
        action: String,
        source: String,
        locator: String,
        outcome: String,
        seen: ScreenObservation? = observation,
        actualPackage: String? = null,
    ) = audit.record(task, action, source, locator, outcome, seen, actualPackage)

    override suspend fun useExperience(conversation: String, id: String): String =
        withContext(dispatcher) {
            val task = requireTask(conversation)
            val seen = checkNotNull(observation) { "OBSERVE_FIRST" }
            val result = experienceStore.use(id, seen)
            check(requireTask(conversation).id == task.id && observation?.id == seen.id) {
                "SCREEN_TASK_CHANGED"
            }
            experienceId = id
            result
        }

    override suspend fun experiences(packageName: String, query: String): String =
        withContext(dispatcher) { experienceStore.find(packageName, query, observation) }
}
