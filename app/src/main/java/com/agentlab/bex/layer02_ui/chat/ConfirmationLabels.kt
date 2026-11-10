package com.agentlab.bex.layer02_ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import java.time.Instant
import java.time.ZoneId

/**
 * 操作标识到用户语言的映射。批准面板只说“要做什么”，
 * 屏幕类操作统一收敛到“操作屏幕 / 截屏”，不跟随模型的动作粒度。
 */
@Composable
internal fun confirmationIntent(operation: String): String = stringResource(when (operation) {
    "capture_screen" -> R.string.confirm_intent_capture
    "tap_screen", "swipe_screen", "click_screen_node", "long_click_screen_node", "set_screen_text",
    "scroll_screen_node", "screen_back", "begin_screen_task", "observe_screen", "wait_for_screen",
    "finish_screen_task", "request_screen_takeover", "extend_screen_scope",
    "enable_screen_access", "authorize_shizuku" -> R.string.confirm_intent_screen
    "open_app" -> R.string.confirm_intent_open_app
    "calendar_permission" -> R.string.confirm_intent_permission
    "create_calendar_event" -> R.string.confirm_intent_create_event
    "update_calendar_event" -> R.string.confirm_intent_update_event
    "delete_calendar_event" -> R.string.confirm_intent_delete_event
    "create_alarm" -> R.string.confirm_intent_create_alarm
    "snooze_alarm" -> R.string.confirm_intent_snooze_alarm
    "dismiss_alarm" -> R.string.confirm_intent_dismiss_alarm
    "show_alarms" -> R.string.confirm_intent_show_alarms
    "android_shell" -> R.string.confirm_intent_shell
    "write_workspace_text" -> R.string.confirm_intent_write_file
    "delete_workspace_file" -> R.string.confirm_intent_delete_file
    "move_workspace_file", "copy_workspace_file", "create_workspace_directory" -> R.string.confirm_intent_move_file
    "write_authorized_text" -> R.string.confirm_intent_write_document
    "share_workspace_file" -> R.string.confirm_intent_share_file
    "show_notification" -> R.string.confirm_intent_notification
    "show_island" -> R.string.confirm_intent_island
    "create_background_task" -> R.string.confirm_intent_create_task
    "cancel_background_task" -> R.string.confirm_intent_cancel_task
    "save_memory" -> R.string.confirm_intent_save_memory
    "delete_memory" -> R.string.confirm_intent_delete_memory
    "create_skill" -> R.string.confirm_intent_create_skill
    "delete_skill" -> R.string.confirm_intent_delete_skill
    "get_current_location" -> R.string.confirm_intent_location
    "recognize_image_text" -> R.string.confirm_intent_ocr
    "extract_pdf_text" -> R.string.confirm_intent_pdf
    else -> R.string.confirm_intent_default
})

/** 时间线时间戳：当天只显示时刻，跨天补日期。 */
internal fun shortTimestamp(at: Long, time: String, date: String): String {
    val zone = ZoneId.systemDefault()
    val moment = Instant.ofEpochMilli(at).atZone(zone)
    return if (moment.toLocalDate() == java.time.LocalDate.now(zone)) time else "$date $time"
}
