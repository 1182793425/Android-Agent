package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.ActionConfirmation
import com.agentlab.bex.layer06_common.model.ConfirmationResolution
import kotlinx.coroutines.delay

/** 确认态替换当前会话输入框：只说明“要做什么”，不展开参数。 */
private const val REJECT_SECONDS = 30

@Composable
internal fun ActionConfirmationInput(request: ActionConfirmation, interactive: Boolean,
    onResolve: (String, ConfirmationResolution) -> Unit, modifier: Modifier = Modifier) {
    var selected by rememberSaveable(request.id) { mutableStateOf(request.choices.firstOrNull()?.id ?: "confirm") }
    var grant by rememberSaveable(request.id) { mutableStateOf(false) }
    var remaining by remember(request.id) { mutableIntStateOf(REJECT_SECONDS) }
    var answered by remember(request.id) { mutableStateOf(false) }
    val resolve by rememberUpdatedState(onResolve)
    val answer: (ConfirmationResolution) -> Unit = { resolution ->
        if (!answered) {
            answered = true
            resolve(request.id, resolution)
        }
    }
    LaunchedEffect(request.id, interactive) {
        if (!interactive) return@LaunchedEffect
        while (remaining > 0 && !answered) {
            delay(1_000)
            if (!answered) remaining -= 1
        }
        // 无人操作时自动拒绝，让等待中的任务立即收口。
        if (!answered) answer(ConfirmationResolution(null, automatic = true))
    }
    val intent = confirmationIntent(request.operation)
    BexPanel(modifier, color = BexTheme.colors.panel, shape = BexShapes.panel) {
        Column(Modifier.padding(BexStyle.lg), verticalArrangement = Arrangement.spacedBy(BexStyle.md)) {
            BexText(intent, style = BexTheme.heading)
            BexText(stringResource(R.string.confirm_is_allowed), style = BexTheme.body, color = BexTheme.colors.muted)
            if (request.choices.isNotEmpty()) {
                BexText(stringResource(R.string.confirm_choose_calendar), style = BexTheme.caption, color = BexTheme.colors.muted)
                request.choices.forEach { choice ->
                    BexButton({ selected = choice.id }, Modifier.fillMaxWidth(), enabled = interactive, selected = selected == choice.id) {
                        BexText(choice.label, Modifier.weight(1f), style = BexTheme.caption)
                    }
                }
            }
            if (request.grantable) {
                BexToggleRow(stringResource(R.string.confirm_grant_toggle), grant, { grant = it }, enabled = interactive)
                BexText(stringResource(R.string.confirm_grant_scope, intent), style = BexTheme.caption, color = BexTheme.colors.muted)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                BexButton({ answer(ConfirmationResolution(null)) }, Modifier.weight(1f), enabled = interactive) {
                    BexText(stringResource(R.string.confirm_reject_seconds, remaining))
                }
                BexButton({ answer(ConfirmationResolution(selected, grant && request.grantable)) }, Modifier.weight(1f), enabled = interactive, filled = true) {
                    BexText(stringResource(if (request.operation == "calendar_permission") R.string.confirm_grant_permission else R.string.confirm_allow))
                }
            }
            BexText(stringResource(R.string.confirm_auto_reject_hint), style = BexTheme.caption, color = BexTheme.colors.muted)
        }
    }
}
