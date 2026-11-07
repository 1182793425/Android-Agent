package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer01_execution.ExecutionRuntime
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.launch
import org.json.*

/** 浮层只提交用户控制，不包含规划或系统调用。 */
@Composable
internal fun ScreenFloatingControls(runtime: ExecutionRuntime) {
    val task by runtime.screen.state.collectAsState()
    if (task == null) return
    BexPanel(shape = BexShapes.panel, color = BexTheme.colors.panel) {
        Row(
            Modifier.padding(BexStyle.xs),
            horizontalArrangement = Arrangement.spacedBy(BexStyle.xs),
        ) {
            BexToolButton(
                { runtime.screen.pause() },
                description = stringResource(R.string.screen_takeover),
                compact = true,
            ) {
                BexIcon(R.drawable.ic_retry, null)
            }
            BexToolButton(
                { runtime.screen.stop() },
                description = stringResource(R.string.chat_stop),
                compact = true,
            ) {
                BexIcon(R.drawable.ic_stop, null, tint = BexTheme.colors.error)
            }
        }
    }
}

@Composable
internal fun ScreenTaskPage(runtime: ExecutionRuntime, active: Boolean, onBack: () -> Unit) {
    val task by runtime.screen.state.collectAsState()
    val notice by runtime.screen.notice.collectAsState()
    var page by rememberSaveable { mutableIntStateOf(0) }
    var experiences by rememberSaveable { mutableStateOf(false) }
    var records by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var events by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var selectedRun by rememberSaveable { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    var accessFailed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(active, experiences, selectedRun, page) {
        if (active) {
            suspend fun refresh() {
                try {
                    records =
                        runtime.screenRecords(
                            if (experiences) "screen-experiences" else "screen-tasks",
                            page * 32,
                        )
                    events =
                        selectedRun?.let { runtime.screenRecords("screen-events:" + it) }.orEmpty()
                    failed = false
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    failed = true
                }
            }
            refresh()
            runtime.agentRecordChanges().collect {
                if (
                    it == (if (experiences) "screen-experiences" else "screen-tasks") ||
                        (selectedRun != null && it == "screen-events:" + selectedRun)
                )
                    refresh()
            }
        }
    }
    val parsedRecords by
        produceState<List<ScreenRecordRow>>(emptyList(), records) {
            value =
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    records.entries.map { ScreenRecordRow(it.key, JSONObject(it.value)) }
                }
        }
    val visibleSteps by
        produceState<List<JSONObject>>(
            emptyList(),
            parsedRecords,
            events,
            selectedRun,
            experiences,
        ) {
            value =
                kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                    if (experiences)
                        parsedRecords
                            .firstOrNull { it.id == selectedRun }
                            ?.value
                            ?.optJSONArray("steps")
                            ?.let { array ->
                                (0 until array.length()).map { array.getJSONObject(it) }
                            }
                            .orEmpty()
                    else events.toSortedMap(compareByDescending { it }).values.map(::JSONObject)
                }
        }
    BexPanel(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
            BexHeader(
                title = stringResource(R.string.screen_access_title),
                leading = {
                    BexButton(onBack) {
                        BexIcon(R.drawable.ic_chevron_left, stringResource(R.string.close))
                    }
                },
            )
            Row(Modifier.fillMaxWidth()) {
                BexButton(
                    {
                        experiences = false
                        selectedRun = null
                        page = 0
                    },
                    Modifier.weight(1f),
                    selected = !experiences,
                ) {
                    BexText(stringResource(R.string.screen_runs))
                }
                BexButton(
                    {
                        experiences = true
                        selectedRun = null
                        page = 0
                    },
                    Modifier.weight(1f),
                    selected = experiences,
                ) {
                    BexText(stringResource(R.string.screen_experiences))
                }
            }
            LazyColumn(
                Modifier.weight(1f),
                contentPadding = PaddingValues(BexStyle.lg),
                verticalArrangement = Arrangement.spacedBy(BexStyle.md),
            ) {
                item(key = "explanation") {
                    BexText(
                        stringResource(R.string.screen_controls_hint),
                        style = BexTheme.caption,
                        color = BexTheme.colors.muted,
                    )
                }
                item(key = "accessibility-settings") {
                    BexButton({
                        scope.launch {
                            try {
                                runtime.screen.enableAccessibility()
                                accessFailed = false
                            } catch (e: kotlinx.coroutines.CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                accessFailed = true
                                ExecutionLog.record(
                                    stage = "screen-access-settings",
                                    outcome = "FAILED",
                                    error = e,
                                )
                            }
                        }
                    }) {
                        BexText(stringResource(R.string.screen_access_settings))
                    }
                }
                if (accessFailed)
                    item(key = "accessibility-error") {
                        BexText(
                            stringResource(R.string.screen_access_settings_failed),
                            color = BexTheme.colors.error,
                        )
                    }
                task?.let { current ->
                    item(key = "current") {
                        Column(verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                            BexText(current.goal)
                            BexText(
                                stringResource(screenPhase(current.phase)) +
                                    " · " +
                                    current.steps +
                                    "/120",
                                style = BexTheme.caption,
                            )
                            BexToggleRow(
                                stringResource(R.string.screen_learn),
                                current.learn,
                                { runtime.screen.setLearning(it) },
                            )
                            if (current.demonstrationSuspended)
                                BexText(
                                    stringResource(R.string.screen_demo_suspended),
                                    color = BexTheme.colors.error,
                                )
                            BexText(
                                stringResource(R.string.screen_privacy),
                                style = BexTheme.caption,
                                color = BexTheme.colors.muted,
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                                if (current.phase == ScreenTaskPhase.RUNNING)
                                    BexButton({ runtime.screen.pause() }) {
                                        BexText(stringResource(R.string.screen_takeover))
                                    }
                                if (
                                    current.phase in
                                        setOf(
                                            ScreenTaskPhase.PAUSED,
                                            ScreenTaskPhase.AWAITING_CONFIRMATION,
                                        )
                                )
                                    BexButton(
                                        runtime::resumeScreen,
                                        enabled =
                                            current.conversation !in runtime.state.value.busyIds,
                                    ) {
                                        BexText(stringResource(R.string.screen_resume))
                                    }
                                BexButton({ runtime.screen.stop() }) {
                                    BexText(
                                        stringResource(R.string.chat_stop),
                                        color = BexTheme.colors.error,
                                    )
                                }
                            }
                            if (
                                current.phase in
                                    setOf(
                                        ScreenTaskPhase.AWAITING_CONFIRMATION,
                                        ScreenTaskPhase.PAUSED,
                                    )
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                                    BexButton({ runtime.confirmScreen(true, current.learn) }) {
                                        BexText(stringResource(R.string.screen_success))
                                    }
                                    BexButton({ runtime.confirmScreen(false, current.learn) }) {
                                        BexText(stringResource(R.string.screen_unsuccessful))
                                    }
                                }
                                BexButton({ runtime.confirmScreen(true, false) }) {
                                    BexText(stringResource(R.string.screen_no_learning))
                                }
                            }
                        }
                    }
                }
                if (page > 0 || records.size == 32)
                    item(key = "pages") {
                        Row(horizontalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                            if (page > 0)
                                BexButton({
                                    page--
                                    selectedRun = null
                                }) {
                                    BexText(stringResource(R.string.screen_previous_page))
                                }
                            if (records.size == 32)
                                BexButton({
                                    page++
                                    selectedRun = null
                                }) {
                                    BexText(stringResource(R.string.screen_next_page))
                                }
                        }
                    }
                if (notice != null)
                    item(key = "notice") {
                        BexText(
                            stringResource(
                                if (notice == "EXPERIENCE_SAVE_FAILED")
                                    R.string.screen_learning_failed
                                else if (notice == "TASK_BUDGET") R.string.screen_budget_reached
                                else R.string.error_storage
                            ),
                            color = BexTheme.colors.error,
                        )
                    }
                if (failed)
                    item(key = "failed") {
                        BexText(
                            stringResource(R.string.error_storage),
                            color = BexTheme.colors.error,
                        )
                    }
                parsedRecords.forEach { entry ->
                    val record = entry.value
                    item(key = "record:" + entry.id, contentType = "screen-record") {
                        Column(verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                            BexButton({
                                selectedRun = if (selectedRun == entry.id) null else entry.id
                            }) {
                                BexText(record.optString("goal"), Modifier.weight(1f), maxLines = 2)
                            }
                            BexText(
                                stringResource(
                                    screenPhase(
                                        runCatching {
                                                ScreenTaskPhase.valueOf(record.optString("phase"))
                                            }
                                            .getOrDefault(ScreenTaskPhase.INTERRUPTED)
                                    )
                                ) +
                                    " · " +
                                    java.time.Instant.ofEpochMilli(record.optLong("started_at"))
                                        .atZone(java.time.ZoneId.systemDefault())
                                        .toLocalDateTime()
                                        .toString(),
                                style = BexTheme.caption,
                                color = BexTheme.colors.muted,
                            )
                            if (experiences) {
                                BexText(
                                    stringResource(
                                        if (
                                            record.optString("stage") ==
                                                "REUSABLE_WITH_VERIFICATION"
                                        )
                                            R.string.screen_experience_confirmed
                                        else R.string.screen_experience_candidate
                                    ),
                                    style = BexTheme.caption,
                                    color = BexTheme.colors.muted,
                                )
                                BexText(
                                    stringResource(
                                        R.string.screen_experience_feedback,
                                        record.optInt("successes"),
                                        record.optInt("failures"),
                                    ),
                                    style = BexTheme.caption,
                                )
                                if (record.optBoolean("steps_truncated"))
                                    BexText(
                                        stringResource(R.string.screen_experience_truncated),
                                        style = BexTheme.caption,
                                        color = BexTheme.colors.error,
                                    )
                            }
                            if (selectedRun == entry.id && (experiences || task?.id != entry.id))
                                BexButton({
                                    if (experiences) runtime.deleteScreenExperience(entry.id)
                                    else runtime.deleteScreenRun(entry.id)
                                    selectedRun = null
                                }) {
                                    BexText(
                                        stringResource(R.string.delete),
                                        color = BexTheme.colors.error,
                                    )
                                }
                        }
                    }
                    if (selectedRun == entry.id) {
                        val steps = visibleSteps
                        items(
                            steps.size,
                            key = { entry.id + ":step:" + it },
                            contentType = { "screen-step" },
                        ) { index ->
                            val step = steps[index]
                            ScreenStep(index + 1, step)
                        }
                    }
                }
            }
        }
    }
}

private fun screenPhase(phase: ScreenTaskPhase) =
    when (phase) {
        ScreenTaskPhase.RUNNING -> R.string.screen_running
        ScreenTaskPhase.PAUSED -> R.string.screen_paused
        ScreenTaskPhase.AWAITING_CONFIRMATION -> R.string.screen_verify
        ScreenTaskPhase.COMPLETED -> R.string.screen_complete
        ScreenTaskPhase.INTERRUPTED -> R.string.screen_interrupted
    }

@Composable
private fun ScreenStep(number: Int, step: JSONObject) {
    val source =
        stringResource(
            if (step.optString("source") == "human") R.string.screen_human
            else R.string.screen_agent
        )
    val action =
        when (step.optString("action")) {
            "click",
            "tap" -> R.string.screen_action_click
            "long_click" -> R.string.screen_action_long_click
            "set_text" -> R.string.screen_action_text
            "back" -> R.string.screen_action_back
            "scroll",
            "scroll_forward",
            "scroll_backward",
            "swipe" -> R.string.screen_action_scroll
            "wait_for_change",
            "wait_for_text_parameter" -> R.string.screen_action_wait
            else -> R.string.screen_action_observe
        }
    val outcome =
        when (step.optString("outcome")) {
            "VERIFIED" -> R.string.screen_step_verified
            "FAILED" -> R.string.screen_step_failed
            "NOT_EXECUTED" -> R.string.screen_step_not_executed
            "INTENDED" -> R.string.screen_step_intended
            else -> R.string.screen_step_unknown
        }
    Column(verticalArrangement = Arrangement.spacedBy(BexStyle.xs)) {
        BexText(
            stringResource(
                R.string.screen_step_summary,
                number,
                source,
                stringResource(action),
                stringResource(outcome),
            ),
            style = BexTheme.caption,
        )
        BexText(
            java.time.Instant.ofEpochMilli(step.optLong("time"))
                .atZone(java.time.ZoneId.systemDefault())
                .toLocalDateTime()
                .toString(),
            style = BexTheme.caption,
            color = BexTheme.colors.muted,
        )
        val raw = step.optString("locator")
        val locator =
            runCatching {
                    JSONObject(raw).let {
                        it.optString("resource").ifBlank { it.optString("class") }
                    }
                }
                .getOrDefault(raw)
        if (locator.isNotBlank())
            BexText(locator, style = BexTheme.caption, color = BexTheme.colors.muted)
    }
}

private data class ScreenRecordRow(val id: String, val value: JSONObject)
