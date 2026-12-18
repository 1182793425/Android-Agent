package com.agentlab.bex.layer02_ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer01_execution.ExecutionRuntime
import com.agentlab.bex.layer02_ui.chat.ScreenTaskPage
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.ChatSnapshot

/** 界面稳定等待的可选档位；不同手机与应用加载差异很大，因此给固定档位而不是任意输入。 */
private data class SettleOption(val millis: Int, val label: Int)

private val settleOptions = listOf(
    SettleOption(0, R.string.screen_settle_off),
    SettleOption(350, R.string.screen_settle_default),
    SettleOption(600, R.string.screen_settle_600),
    SettleOption(1000, R.string.screen_settle_1000),
    SettleOption(1500, R.string.screen_settle_1500),
    SettleOption(2500, R.string.screen_settle_2500),
    SettleOption(4000, R.string.screen_settle_4000),
    SettleOption(6000, R.string.screen_settle_6000),
)

/** 屏幕操作设置：操作后等待时长与当前任务入口。 */
@Composable
internal fun ScreenSettingsScreen(snapshot: ChatSnapshot, runtime: ExecutionRuntime, onBack: () -> Unit,
    active: Boolean) {
    val scroll = rememberScrollState()
    var taskOpen by remember { mutableStateOf(false) }
    var taskSettled by remember { mutableStateOf(false) }
    BackHandler(enabled = active) { if (taskOpen) taskOpen = false else onBack() }
    Box(Modifier.fillMaxSize()) {
        SettingsFrame(stringResource(R.string.screen_access_title), onBack, scroll) {
            SettingsGroup(stringResource(R.string.screen_settle_group)) {
                settleOptions.forEach { option ->
                    BexMenuItem(stringResource(option.label), { runtime.setScreenSettle(option.millis) },
                        selected = snapshot.settings.screenSettleMs == option.millis,
                        enabled = !snapshot.savingSettings && "screen-settle" !in snapshot.pendingCapabilitySettings)
                }
            }
            BexFormHint(stringResource(R.string.screen_settle_hint, snapshot.settings.screenSettleMs))
            SettingsGroup(stringResource(R.string.screen_current_task_group)) {
                BexMenuItem(stringResource(R.string.screen_task_open), { taskOpen = true },
                    subtitle = stringResource(R.string.screen_task_open_hint))
            }
        }
        BexPageOverlay(visible = taskOpen, onBack = { taskOpen = false }, backEnabled = active && taskOpen,
            keepComposed = taskSettled, onOpened = { taskSettled = true }, onClosed = { taskSettled = false }) {
            ScreenTaskPage(runtime, active && taskOpen, onBack = { taskOpen = false })
        }
    }
}
