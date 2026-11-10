package com.agentlab.bex.layer01_execution

import com.agentlab.bex.layer06_common.model.*
import java.util.UUID
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.*

/** 结果卡片正文上限：超过这个长度回对话页阅读，不在浮层里截断长答案。 */
private const val RESULT_SUMMARY_LIMIT = 400

/** 界面稳定等待上限：覆盖带广告或跳转的慢应用，同时避免工具调用被无限拖长。 */
private const val MAX_SETTLE_MS = 8_000L

/** 一个设备只有一个屏幕任务；普通会话和不占屏幕的能力仍独立并行。 */
class ScreenCoordinator(
    private val platform: ScreenPlatform,
    private val records: RecordRepository,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main.immediate,
    private val loadDelayMillis: Long = 350,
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
    /** 任务收尾的浮层结果；为空表示没有正在展示的结果卡片。 */
    private val resultNotices = MutableStateFlow<ScreenResultNotice?>(null)
    val resultNotice = resultNotices.asStateFlow()
    private var observation: ScreenObservation? = null
    private var nextObservationNanos = 0L
    /** 设置页可调的“操作后等待”，缺省沿用构造参数（测试传 0）。 */
    var settleMillis: () -> Long = { loadDelayMillis }
    private var unreadableWaits = 0
    private var nodeFailures = 0
    private var requireVisualAction = false
    private var actionJob: Job? = null
    private var deadlineJob: Job? = null
    private var startedElapsed = 0L
    private var ownerTurn: String? = null
    private var ownerTurnFinished = false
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

    /** 胶囊只展示当前步骤：不落盘、不写审计、不重发通知。 */
    private fun publishStep(step: String) {
        val task = mutable.value ?: return
        if (task.phase != ScreenTaskPhase.RUNNING || task.step == step) return
        mutable.value = task.copy(step = step)
    }

    private fun stepOf(kind: String): String = when (kind) {
        "click" -> "click"
        "long_click" -> "long_click"
        "set_text" -> "set_text"
        "scroll_forward", "scroll_backward" -> "scroll"
        "swipe" -> "swipe"
        "tap" -> "tap"
        "back" -> "back"
        else -> ""
    }

    private var lastHumanDecision = ""
    private var lastHumanTime = 0L
    var onStop: (String, String) -> Unit = { _, _ -> }
    var onControls: (ScreenTaskState?) -> Unit = {}
    var onResult: (ScreenResultNotice?) -> Unit = {}
    /** 截图期间隐藏接管浮层，边框与胶囊不能进入模型输入。 */
    var onCapture: (Boolean) -> Unit = {}
    /** 第二个参数表示用户主动要求返回，自动收尾为 false。 */
    var onReturnToApp: suspend (ScreenTaskState, Boolean) -> Unit = { _, _ -> }
    var takeoverMessage: (String) -> String = { it }
    var unreadableWaitReason: () -> String = { "SCREEN_UNCHANGED_WITHOUT_READABLE_CONTENT" }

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
                if (task == null || (ownerTurnFinished && task.phase != ScreenTaskPhase.RUNNING)) {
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

    override suspend fun status(): String = withContext(dispatcher) {
        val task = mutable.value
        JSONObject(platform.status())
            .put("screen_task_phase", task?.phase?.name ?: JSONObject.NULL)
            .put("device_lease_active", task != null && !ownerTurnFinished)
            .put("screen_task_pending_feedback", task != null && ownerTurnFinished)
            .toString()
    }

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
                // 上轮已停止操作、仅待用户反馈时，允许用户明确发起新的屏幕任务。
                val previous = mutable.value
                if (previous != null && ownerTurnFinished && previous.phase in
                    setOf(ScreenTaskPhase.AWAITING_CONFIRMATION, ScreenTaskPhase.PAUSED)) {
                    // 保留未确认记录，不自动学习，也不让反馈记录继续持有设备租约。
                    records.put("screen-tasks", previous.id, encode(previous)
                        .put("device_lease_released", true).toString())
                    deadlineJob?.cancel()
                    cancelHumanSamples()
                    observation = null
                    platform.invalidate()
                    mutable.value = null
                    onControls(null)
                }
                check(mutable.value == null) { "DEVICE_BUSY_OR_TASK_REQUIRES_USER_RESOLUTION" }
                notices.value = null
                cancelHumanSamples()
                lastHumanDecision = ""
                lastHumanTime = 0
                startedElapsed = System.nanoTime()
                ownerTurn = turn
                ownerTurnFinished = false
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
                nodeFailures = 0
                unreadableWaits = 0
                requireVisualAction = false
                nextObservationNanos = 0L
                observation = null
                platform.invalidate()
                val started = task.copy(step = "open_app")
                resultNotices.value = null
                onResult(null)
                mutable.value = started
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
                onControls(started)
                JSONObject()
                    .put("task", task.id)
                    .put("status", "RUNNING")
                    .put("learning_enabled", task.learn)
                    .put("app_opened", false)
                    .put("allowed_packages", JSONArray(task.packages.toList()))
                    .put("next_action", JSONObject().put("tool", "open_app")
                        .put("package_name", task.packages.singleOrNull() ?: JSONObject.NULL))
                    .put(
                        "instruction",
                        "任务已建立，但没有打开应用。先用open_app打开本次目标包，再observe_screen获取快照；不能把仍在BEX界面解释为权限拒绝。每个动作后使用新观察，最终结果需要用户确认。单任务最多120个动作和15分钟，等待采用有界条件检测。",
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

    private fun settleWindow(): Long = settleMillis().coerceIn(0, MAX_SETTLE_MS)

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

    /** 等待页面过渡后读取，最多额外等待一秒；不要求广告、时钟等整屏内容静止。 */
    private suspend fun observeLoaded(task: ScreenTaskState): ScreenObservation {
        val remaining = ((nextObservationNanos - System.nanoTime()) / 1_000_000).coerceAtLeast(0)
        if (remaining > 0) delay(remaining.coerceAtMost(settleWindow()))
        val deadline = System.nanoTime() + 1_000_000_000L
        while (true) {
            check(requireTask(task.conversation).id == task.id) { "SCREEN_TASK_CHANGED" }
            try {
                val latest = platform.observe(task.packages)
                scoped(task, latest)
                val nodes = JSONObject(latest.json).optJSONArray("nodes")
                val actionable = nodes != null && (0 until nodes.length()).any { index ->
                    nodes.getJSONObject(index).let { it.optBoolean("enabled", true) &&
                        (it.optBoolean("clickable") || it.optBoolean("editable") ||
                            it.optString("class").endsWith("EditText")) }
                }
                if (actionable || System.nanoTime() >= deadline) return latest
            } catch (e: IllegalStateException) {
                if (e.message !in setOf("SCREEN_UNREADABLE", "SCREEN_CHANGED_DURING_OBSERVATION", "FOREGROUND_CHANGED") ||
                    System.nanoTime() >= deadline) throw e
            }
            delay(200)
        }
    }

    private suspend fun nodeRecovery(task: ScreenTaskState, seen: ScreenObservation, code: String): String {
        nodeFailures++
        requireVisualAction = requireVisualAction || nodeFailures >= 2 || JSONObject(seen.json).optBoolean("truncated")
        observation = null
        platform.invalidate()
        nextObservationNanos = System.nanoTime() + settleWindow() * 1_000_000
        val output = JSONObject().put("error", code).put("failed", true).put("verified", false)
            .put("action_executed", false).put("operation_may_have_executed", false)
            .put("recovery_strategy", if (requireVisualAction) "SCREENSHOT" else "REOBSERVE_AFTER_LOAD")
            .put("instruction", if (requireVisualAction)
                "节点树截断或节点连续失效。停止重复节点点击；用返回的新screen快照ID调用capture_screen，根据实际图片重新定位并tap_screen。截图失败则报告障碍，不盲点。"
                else "该节点未执行。已等待页面加载并重读，核对新screen中的节点后再操作；不要重放旧路径。")
        try {
            val after = observeLoaded(task)
            check(requireTask(task.conversation).id == task.id) { "SCREEN_TASK_CHANGED" }
            observation = after
            output.put("screen", JSONObject(after.json))
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { output.put("observation_error", e.message?.take(160)) }
        return output.toString()
    }

    override suspend fun observe(conversation: String): String =
        withContext(dispatcher) {
            lock.withLock {
                val task = requireTask(conversation)
                publishStep("observe_screen")
                observation = null
                val result = try {
                    observeLoaded(task)
                } catch (e: IllegalStateException) {
                    check(requireTask(conversation).id == task.id) { "SCREEN_TASK_CHANGED" }
                    if (e.message != "AGENT_WINDOW_REQUIRES_OPEN_APP") throw e
                    // 应用尚未打开与系统确认窗口是不同障碍，不要求用户处理不存在的权限弹窗。
                    platform.invalidate()
                    return@withLock JSONObject()
                        .put("error", "TASK_APP_NOT_FOREGROUND")
                        .put("failed", true).put("verified", false).put("permission_denied", false)
                        .put("allowed_packages", JSONArray(task.packages.toList()))
                        .put("next_action", JSONObject().put("tool", "open_app")
                            .put("package_name", task.packages.singleOrNull() ?: JSONObject.NULL))
                        .put("instruction", "当前是BEX自身界面，尚未观察到任务应用；先打开本次目标应用，再重新观察。不要重复读取BEX或要求用户关闭权限窗口。")
                        .toString()
                }
                check(requireTask(conversation).id == task.id) { "SCREEN_TASK_CHANGED" }
                scoped(task, result)
                observation = result
                JSONObject(result.json)
                    .put("recommended_strategy", if (requireVisualAction) "SCREENSHOT" else "ACCESSIBILITY_TREE")
                    .put("instruction", if (requireVisualAction) "节点路径已不可靠，下一步capture_screen并根据图片定位，不再重复节点路径。" else "按当前节点操作，页面过渡后重新观察。")
                    .toString()
            }
        }

    override suspend fun screenshot(conversation: String, observation: String): VisionFrame =
        withContext(dispatcher) {
            lock.withLock {
                val task = requireTask(conversation)
                val seen = checkNotNull(this@ScreenCoordinator.observation) { "OBSERVE_FIRST" }
                scoped(task, seen)
                check(seen.id == observation) { "STALE_OBSERVATION" }
                publishStep("capture_screen")
                // 刚做完动作时同样先等界面稳定，避免截到过渡中的画面。
                val remaining = ((nextObservationNanos - System.nanoTime()) / 1_000_000).coerceAtLeast(0)
                if (remaining > 0) delay(remaining.coerceAtMost(settleWindow()))
                onCapture(true)
                try {
                    // 留出至少两帧让浮层完成重绘，再抓取屏幕。
                    delay(64)
                    platform.screenshot(observation)
                } finally {
                    onCapture(false)
                }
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
                publishStep(stepOf(action.kind))
                val nodes = JSONObject(seen.json).getJSONArray("nodes")
                val target =
                    (0 until nodes.length())
                        .map { nodes.getJSONObject(it) }
                        .firstOrNull { it.optString("id") == action.node }
                val nodeAction = action.kind in setOf("click", "long_click", "set_text", "scroll_forward", "scroll_backward")
                if (nodeAction && (target == null || requireVisualAction))
                    return@withLock nodeRecovery(task, seen, if (requireVisualAction)
                        "NODE_STRATEGY_REQUIRES_SCREENSHOT" else "NODE_NOT_IN_OBSERVATION")
                val locator =
                    target
                        ?.let {
                            JSONObject()
                                .put("resource", it.optString("resource"))
                                .put("class", it.optString("class"))
                                .toString()
                        }
                        .orEmpty()
                val result = try {
                    dispatch(task, action.kind, locator, seen) { platform.act(observation, action) }
                } catch (e: IllegalStateException) {
                    if (!nodeAction || e.message !in setOf("NODE_CHANGED", "NODE_NOT_FOUND", "STALE_OBSERVATION")) throw e
                    return@withLock nodeRecovery(task, seen, e.message.orEmpty())
                }
                val actionResult = JSONObject(result)
                if (nodeAction && actionResult.has("accepted") && !actionResult.optBoolean("accepted")) {
                    requireVisualAction = true
                    return@withLock nodeRecovery(task, seen, "NODE_ACTION_NOT_ACCEPTED")
                }
                if (actionResult.optBoolean("accepted")) {
                    nodeFailures = 0
                    if (action.kind in setOf("tap", "swipe")) requireVisualAction = false
                }
                if (action.kind != "set_text") return@withLock result
                val output = JSONObject(result)
                if (!output.optBoolean("accepted")) return@withLock result
                // 输入会改变布局并可能唤起键盘，随结果交付新观察，避免模型复用输入前节点。
                try {
                    val current = requireTask(conversation)
                    val after = observeLoaded(current)
                    check(requireTask(conversation).id == task.id) { "SCREEN_TASK_CHANGED" }
                    scoped(current, after)
                    this@ScreenCoordinator.observation = after
                    output.put("screen", JSONObject(after.json))
                    output.put("next_action", "USE_RETURNED_SCREEN_OBSERVATION")
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // 输入已执行，观察失败不能将其误报成输入失败或自动重填。
                    this@ScreenCoordinator.observation = null
                    platform.invalidate()
                    output.put("next_action", "OBSERVE_SCREEN_BEFORE_NEXT_ACTION_DO_NOT_REPEAT_INPUT")
                    output.put("observation_error", e.message?.take(160))
                }
                output.toString()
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
            if (json.optBoolean("accepted")) {
                unreadableWaits = 0
                nextObservationNanos = System.nanoTime() + settleWindow() * 1_000_000
            }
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
            // 平台在注入前拒绝快照或目标时，没有执行副作用，不能误报“可能已执行”。
            val rejectedBeforeInput = e is ScreenPreconditionException || (e is IllegalStateException && e.message in setOf(
                "DYNAMIC_COORDINATE_REQUIRES_CAPTURE_SCREEN", "COORDINATE_TARGET_CHANGED_REOBSERVE", "STALE_OBSERVATION", "FOREGROUND_CHANGED", "NODE_CHANGED", "NODE_NOT_FOUND",
                "SCREEN_OFF", "SCREEN_LOCKED", "SCREEN_UNREADABLE",
                "SYSTEM_OR_AGENT_WINDOW_REQUIRES_USER", "SYSTEM_WINDOW_REQUIRES_USER",
                "AGENT_WINDOW_REQUIRES_OPEN_APP", "PASSWORD_FIELD_REQUIRES_USER",
                "ACCESSIBILITY_DISCONNECTED",
            ))
            if (!dispatched || (result == null && rejectedBeforeInput)) throw e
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
            publishStep("wait")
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
                    unreadableWaits = 0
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
            val nodes = JSONObject(latest.json).optJSONArray("nodes")
            val readable = nodes != null && (0 until nodes.length()).any { index ->
                nodes.getJSONObject(index).let { it.optBoolean("password") || it.optBoolean("editable") ||
                    it.optString("text").isNotBlank() || it.optString("description").isNotBlank() }
            }
            unreadableWaits = if (text.isBlank() && !readable) unreadableWaits + 1 else 0
            if (unreadableWaits >= 2) {
                val handover = JSONObject(handoff(conversation, unreadableWaitReason()))
                return@withContext handover.put("matched", false).put("condition_timed_out", true)
                    .put("action_executed", false).put("do_not_repeat_previous_action", true).toString()
            }
            JSONObject()
                .put("matched", false)
                .put("verified", false)
                .put("failed", true)
                .put("error", "SCREEN_CONDITION_TIMEOUT")
                .put("action_executed", false)
                .put("instruction", "等待条件未满足不等于上一动作失败；不要重复已受理的提交。无可读控件时依据截图核对，或请求用户接管。")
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
                .put("user_message", takeoverMessage(reason))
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
                publishStep("finish")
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
                ownerTurnFinished = false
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
        val stoppedTurn = ownerTurn.orEmpty()
        val interruptedRecord = encode(task.copy(phase = ScreenTaskPhase.INTERRUPTED))
            .put("device_lease_released", true).toString()
        deadlineJob?.cancel()
        deadlineJob = null
        cancelHumanSamples()
        actionJob?.cancel()
        // 先撤销租约，再通知对话取消，避免双方停止回调重入。
        mutable.value = null
        resultNotices.value = null
        onResult(null)
        observation = null
        demonstrating = false
        platform.invalidate()
        onControls(null)
        ownerTurn = null
        ownerTurnFinished = true
        onStop(task.conversation, stoppedTurn)
        scope.launch {
            records.put(
                "screen-tasks",
                task.id,
                interruptedRecord,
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
        ) {
            ownerTurn = turn
            ownerTurnFinished = false
        }
    }

    /** 对话取消或失败立即释放当前轮次租约，不把中断伪装成等待成功确认。 */
    fun abortTurn(conversation: String, turn: String) {
        val task = mutable.value
        if (task?.conversation == conversation && ownerTurn == turn && task.phase != ScreenTaskPhase.PAUSED) {
            stop()
            scope.launch {
                // 新任务已经开始时，不用上一轮的返回请求打断它。
                if (mutable.value == null) returnToApp(task, turn)
            }
        }
    }

    suspend fun settle(conversation: String, turn: String, reply: String? = null) =
        withContext(dispatcher) {
            val task = mutable.value ?: return@withContext
            if (task.conversation == conversation && ownerTurn == turn) {
                ownerTurnFinished = true
                if (task.phase == ScreenTaskPhase.PAUSED) {
                    observation = null
                    platform.invalidate()
                    onControls(null)
                    records.put("screen-tasks", task.id, encode(task).put("device_lease_released", true).toString())
                    ExecutionLog.record(conversation, turn, "screen-lease", "RELEASED_PENDING_USER_FEEDBACK")
                    return@withContext
                }
            }
            if (
                task.conversation == conversation &&
                    ownerTurn == turn &&
                    task.phase in setOf(ScreenTaskPhase.RUNNING, ScreenTaskPhase.AWAITING_CONFIRMATION)
            ) {
                observation = null
                platform.invalidate()
                mutable.value = task.copy(phase = ScreenTaskPhase.AWAITING_CONFIRMATION, step = "")
                deadlineJob?.cancel()
                cancelHumanSamples()
                onControls(null)
                try {
                    // finish 已保存摘要，收尾不覆盖它。
                    if (task.phase == ScreenTaskPhase.RUNNING) saveCurrent()
                } finally {
                    // 短结论停在目标应用上方给结果卡片；长答复或空答复回对话页阅读。
                    val notice = resultFor(task, reply)
                    if (notice == null) returnToApp(task, turn) else {
                        resultNotices.value = notice
                        onResult(notice)
                        ExecutionLog.record(conversation, turn, "screen-result", "SHOWN")
                    }
                }
            }
        }

    private fun resultFor(task: ScreenTaskState, reply: String?): ScreenResultNotice? {
        val text = reply?.trim().orEmpty()
        if (text.isEmpty() || text.length > RESULT_SUMMARY_LIMIT) return null
        return ScreenResultNotice(task.conversation, task.id, task.phase == ScreenTaskPhase.AWAITING_CONFIRMATION, text)
    }

    /** 结果卡片两个按钮的落点：返回 BEX 才切前台，点“知道了”留在当前应用。 */
    fun dismissResult(requestReturn: Boolean) {
        val notice = resultNotices.value ?: return
        val task = mutable.value?.takeIf { it.id == notice.taskId }
        resultNotices.value = null
        if (!requestReturn || task == null) {
            onResult(null)
            return
        }
        scope.launch {
            // 卡片先留在屏幕上再发起跳转：窗口可见时启动成功率更高，失败也能让用户重试。
            if (returnToApp(task, ownerTurn.orEmpty(), userInitiated = true)) onResult(null) else {
                resultNotices.value = notice
                onResult(notice)
            }
        }
    }

    /** 返回是否真正发起；用户主动返回时不受旧轮次与新任务接替的限制。 */
    private suspend fun returnToApp(task: ScreenTaskState, turn: String, userInitiated: Boolean = false): Boolean {
        if (!userInitiated && mutable.value?.let { it.id != task.id } == true) return false
        return try {
            onReturnToApp(task, userInitiated)
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            ExecutionLog.record(task.conversation, turn, "screen-return", "FAILED", e)
            false
        }
    }

    private suspend fun saveCurrent() {
        mutable.value?.let { records.put("screen-tasks", it.id, encode(it).toString()) }
    }

    private fun encode(task: ScreenTaskState) =
        JSONObject()
            .put("id", task.id)
            .put("turn", ownerTurn)
            .put("device_lease_released", ownerTurnFinished)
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
