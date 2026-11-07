package com.agentlab.bex.layer02_ui.chat

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R

/** 操作标识只用于展示映射，不参与协议和执行路由。 */
@Composable
internal fun screenToolLabel(operation: String): String =
    stringResource(
        when (operation) {
            "get_device_capabilities" -> R.string.screen_probe
            "enable_screen_access" -> R.string.screen_enable
            "authorize_shizuku" -> R.string.screen_shizuku
            "extend_screen_scope" -> R.string.screen_extend_scope
            "begin_screen_task" -> R.string.screen_begin
            "observe_screen" -> R.string.screen_observe
            "capture_screen" -> R.string.screen_capture
            "click_screen_node" -> R.string.screen_action_click
            "long_click_screen_node" -> R.string.screen_action_long_click
            "set_screen_text" -> R.string.screen_action_text
            "scroll_screen_node" -> R.string.screen_action_scroll
            "tap_screen" -> R.string.screen_action_click
            "swipe_screen" -> R.string.screen_action_scroll
            "screen_back" -> R.string.screen_action_back
            "wait_for_screen" -> R.string.screen_action_wait
            "finish_screen_task" -> R.string.screen_finish
            "find_screen_experience" -> R.string.screen_find_experience
            "use_screen_experience" -> R.string.screen_use_experience
            "request_screen_takeover" -> R.string.screen_takeover
            else -> R.string.screen_access_title
        }
    )
