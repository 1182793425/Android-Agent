package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.ActionConfirmation

/** 确认态替换当前会话输入框；每个按钮只提交当前一次性请求令牌。 */
@Composable
internal fun ActionConfirmationInput(request: ActionConfirmation, interactive: Boolean,
    onResolve: (String, String?) -> Unit, modifier: Modifier = Modifier) {
    var selected by rememberSaveable(request.id) { mutableStateOf(request.choices.firstOrNull()?.id ?: "confirm") }
    BexPanel(modifier, color = BexTheme.colors.panel, shape = BexShapes.panel) {
        Column(Modifier.padding(BexStyle.lg), verticalArrangement = Arrangement.spacedBy(BexStyle.md)) {
            BexText(stringResource(when (request.operation) {
                "create_alarm" -> R.string.confirm_alarm
                "update_calendar_event" -> R.string.confirm_update_event
                "delete_calendar_event" -> R.string.confirm_delete_event
                "show_alarms" -> R.string.confirm_show_alarms
                "dismiss_alarm" -> R.string.confirm_dismiss_alarm
                "snooze_alarm" -> R.string.confirm_snooze_alarm
                "calendar_permission" -> R.string.confirm_calendar_permission
                "create_calendar_event" -> R.string.confirm_calendar
                else -> R.string.confirm_action
            }), style = BexTheme.heading)
            Column(Modifier.fillMaxWidth().heightIn(max = BexStyle.menuMax).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                request.fields.forEach { (key, raw) ->
                    val label = stringResource(when (key) {
                        "preview_truncated" -> R.string.confirm_preview_truncated
                        "operation" -> R.string.confirm_operation
                        "device_context" -> R.string.confirm_device_context
                        "arguments" -> R.string.confirm_arguments
                        "previous" -> R.string.confirm_previous
                        "minutes" -> R.string.confirm_snooze_minutes
                        "time" -> R.string.confirm_time
                        "label" -> R.string.confirm_label
                        "weekdays" -> R.string.confirm_repeat
                        "title" -> R.string.confirm_title
                        "start" -> R.string.confirm_start
                        "end" -> R.string.confirm_end
                        "location" -> R.string.confirm_location
                        else -> R.string.confirm_description
                    })
                    val value = if (key == "weekdays") {
                        if (raw.isBlank()) stringResource(R.string.confirm_once) else {
                            val names = java.text.DateFormatSymbols().shortWeekdays
                            raw.split(',').mapNotNull { it.toIntOrNull() }.joinToString("、") { names[it % 7 + 1] }
                        }
                    } else raw
                    if (value.isNotBlank()) Column(verticalArrangement = Arrangement.spacedBy(BexStyle.xs)) {
                        BexText(label, style = BexTheme.caption, color = BexTheme.colors.muted)
                        BexText(value, style = BexTheme.body)
                    }
                }
                if (request.choices.isNotEmpty()) {
                    BexText(stringResource(R.string.confirm_choose_calendar), style = BexTheme.caption)
                    request.choices.forEach { choice ->
                        BexButton({ selected = choice.id }, Modifier.fillMaxWidth(), enabled = interactive, selected = selected == choice.id) {
                            BexText(choice.label, Modifier.weight(1f), style = BexTheme.caption)
                        }
                    }
                }
            }
            BexText(stringResource(R.string.confirm_wait_hint), style = BexTheme.caption, color = BexTheme.colors.muted)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                BexButton({ onResolve(request.id, null) }, Modifier.weight(1f), enabled = interactive) { BexText(stringResource(R.string.cancel)) }
                BexButton({ onResolve(request.id, selected) }, Modifier.weight(1f), enabled = interactive, filled = true) {
                    BexText(stringResource(if (request.operation == "calendar_permission") R.string.confirm_grant_permission else R.string.confirm_execute))
                }
            }
        }
    }
}
