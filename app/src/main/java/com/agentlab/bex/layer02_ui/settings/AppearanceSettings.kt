package com.agentlab.bex.layer02_ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer01_execution.ExecutionRuntime
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer02_ui.failureText
import com.agentlab.bex.layer06_common.model.*

private fun resource(key: AppearanceKey): Int = when (key) {
    AppearanceKey.SMALL -> R.dimen.bex_text_small
    AppearanceKey.BODY -> R.dimen.bex_text_body
    AppearanceKey.HEADING -> R.dimen.bex_text_heading
    AppearanceKey.TITLE -> R.dimen.bex_text_title
    AppearanceKey.CONTROL -> R.dimen.bex_control_size
    AppearanceKey.ICON -> R.dimen.bex_icon_size
    AppearanceKey.SPACING -> R.dimen.bex_space_lg
    AppearanceKey.CORNER -> R.dimen.bex_corner_radius
    AppearanceKey.PAGE_ENTER -> R.integer.bex_motion_page_enter_ms
    AppearanceKey.PAGE_EXIT -> R.integer.bex_motion_page_exit_ms
    AppearanceKey.DRAWER_ENTER -> R.integer.bex_motion_drawer_enter_ms
    AppearanceKey.DRAWER_EXIT -> R.integer.bex_motion_drawer_exit_ms
    AppearanceKey.MENU_ENTER -> R.integer.bex_motion_menu_enter_ms
    AppearanceKey.MENU_EXIT -> R.integer.bex_motion_menu_exit_ms
    AppearanceKey.WELCOME_ENTER -> R.integer.bex_motion_welcome_enter_ms
    AppearanceKey.WELCOME_EXIT -> R.integer.bex_motion_welcome_exit_ms
    AppearanceKey.ENTER_X1 -> R.fraction.bex_motion_enter_x1
    AppearanceKey.ENTER_Y1 -> R.fraction.bex_motion_enter_y1
    AppearanceKey.ENTER_X2 -> R.fraction.bex_motion_enter_x2
    AppearanceKey.ENTER_Y2 -> R.fraction.bex_motion_enter_y2
    AppearanceKey.EXIT_X1 -> R.fraction.bex_motion_exit_x1
    AppearanceKey.EXIT_Y1 -> R.fraction.bex_motion_exit_y1
    AppearanceKey.EXIT_X2 -> R.fraction.bex_motion_exit_x2
    AppearanceKey.EXIT_Y2 -> R.fraction.bex_motion_exit_y2
}
private fun label(key: AppearanceKey): Int = when (key) {
    AppearanceKey.SMALL -> R.string.appearance_edit_small
    AppearanceKey.BODY -> R.string.appearance_edit_body
    AppearanceKey.HEADING -> R.string.appearance_edit_heading
    AppearanceKey.TITLE -> R.string.appearance_edit_title
    AppearanceKey.CONTROL -> R.string.appearance_edit_control
    AppearanceKey.ICON -> R.string.appearance_edit_icon
    AppearanceKey.SPACING -> R.string.appearance_edit_spacing
    AppearanceKey.CORNER -> R.string.appearance_edit_corner
    AppearanceKey.PAGE_ENTER -> R.string.appearance_edit_page_enter
    AppearanceKey.PAGE_EXIT -> R.string.appearance_edit_page_exit
    AppearanceKey.DRAWER_ENTER -> R.string.appearance_edit_drawer_enter
    AppearanceKey.DRAWER_EXIT -> R.string.appearance_edit_drawer_exit
    AppearanceKey.MENU_ENTER -> R.string.appearance_edit_menu_enter
    AppearanceKey.MENU_EXIT -> R.string.appearance_edit_menu_exit
    AppearanceKey.WELCOME_ENTER -> R.string.appearance_edit_welcome_enter
    AppearanceKey.WELCOME_EXIT -> R.string.appearance_edit_welcome_exit
    AppearanceKey.ENTER_X1 -> R.string.appearance_edit_enter_x1
    AppearanceKey.ENTER_Y1 -> R.string.appearance_edit_enter_y1
    AppearanceKey.ENTER_X2 -> R.string.appearance_edit_enter_x2
    AppearanceKey.ENTER_Y2 -> R.string.appearance_edit_enter_y2
    AppearanceKey.EXIT_X1 -> R.string.appearance_edit_exit_x1
    AppearanceKey.EXIT_Y1 -> R.string.appearance_edit_exit_y1
    AppearanceKey.EXIT_X2 -> R.string.appearance_edit_exit_x2
    AppearanceKey.EXIT_Y2 -> R.string.appearance_edit_exit_y2
}
@Stable
private class AppearanceField(initial: String) {
    var text by mutableStateOf(initial)
}

@Stable
private class AppearanceDraft(values: Map<String, Float>, defaults: Map<String, Float>) {
    val fields = AppearanceKey.entries.associateWith { key -> AppearanceField((values[key.token] ?: defaults.getValue(key.token)).toString()) }
    fun values(): Map<String, Float> = fields.entries.associate { (key, field) -> key.token to (field.text.toFloatOrNull() ?: Float.NaN) }
    fun reset(defaults: Map<String, Float>) { fields.forEach { (key, field) -> field.text = defaults.getValue(key.token).toString() } }
}

/** 外观表单只组合可见项；显示模式独立即时保存，不覆盖未提交的参数草稿。 */
@Composable
internal fun AppearanceSettings(snapshot: ChatSnapshot, runtime: ExecutionRuntime, active: Boolean, onBack: () -> Unit) {
    val density = LocalDensity.current
    val resources = LocalResources.current
    val configuration = LocalConfiguration.current
    val defaults = remember(resources, configuration, density.density, density.fontScale) {
        AppearanceKey.entries.associate { key ->
            val id = resource(key)
            key.token to when (key.unit) {
                AppearanceUnit.DP -> resources.getDimension(id) / density.density
                AppearanceUnit.SP -> with(density) { resources.getDimension(id).toDp().toSp().value }
                AppearanceUnit.MS -> resources.getInteger(id).toFloat()
                AppearanceUnit.FRACTION -> resources.getFraction(id, 1, 1)
            }
        }
    }
    val draft = remember(snapshot.settings.appearance) { AppearanceDraft(snapshot.settings.appearance, defaults) }
    val scroll = rememberLazyListState()
    var invalid by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val edited = remember { { invalid = false; saved = false } }
    val modes = listOf(BexChoice(UiThemeMode.SYSTEM.name, stringResource(R.string.theme_system)),
        BexChoice(UiThemeMode.LIGHT.name, stringResource(R.string.theme_light)),
        BexChoice(UiThemeMode.DARK.name, stringResource(R.string.theme_dark)))
    SettingsListFrame(stringResource(R.string.appearance_settings), onBack, scroll, active = active, footer = {
        Row(Modifier.fillMaxWidth().padding(BexStyle.lg), horizontalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
            BexButton({
                val values = draft.values()
                invalid = !AppearanceKey.valid(values)
                if (!invalid) {
                    focus.clearFocus(); keyboard?.hide()
                    runtime.saveAppearance(values) { saved = true }
                }
            }, Modifier.weight(1f), enabled = active && !snapshot.savingSettings, filled = true) {
                BexText(stringResource(R.string.save), color = BexTheme.colors.onAccent)
            }
            BexButton({
                focus.clearFocus(); keyboard?.hide()
                runtime.resetAppearance { draft.reset(defaults); invalid = false; saved = true }
            }, Modifier.weight(1f), enabled = active && !snapshot.savingSettings, selected = true) {
                BexText(stringResource(R.string.reset_defaults))
            }
        }
    }) {
        item(key = "display_mode", contentType = "display_mode") {
            BexDropdown(modes.first { it.id == snapshot.settings.themeMode.name }.label, snapshot.settings.themeMode.name,
                modes, { saved = false; runtime.selectThemeMode(UiThemeMode.valueOf(it)) },
                active = active, enabled = active && !snapshot.savingSettings,
                title = stringResource(R.string.theme_mode), helper = stringResource(R.string.theme_mode_help))
        }
        if (invalid) item(key = "invalid", contentType = "status") { BexFormHint(stringResource(R.string.error_appearance), color = BexTheme.colors.error) }
        if (saved) item(key = "saved", contentType = "status") { BexFormHint(stringResource(R.string.saved_locally)) }
        snapshot.failure?.let { failure -> item(key = "failure", contentType = "status") { BexFormHint(stringResource(failureText(failure)), color = BexTheme.colors.error) } }
        items(AppearanceKey.entries, key = { it.token }, contentType = { "appearance_parameter" }) { key ->
            AppearanceParameter(key, draft.fields.getValue(key), edited)
        }
    }
}

@Composable
private fun AppearanceParameter(key: AppearanceKey, field: AppearanceField, onEdited: () -> Unit) {
    val unit = when (key.unit) {
        AppearanceUnit.DP -> "dp"
        AppearanceUnit.SP -> "sp"
        AppearanceUnit.MS -> "ms"
        AppearanceUnit.FRACTION -> "0–1"
    }
    BexField(field.text, { field.text = it; onEdited() }, stringResource(label(key)) + " (" + unit + ")",
        keyboardType = KeyboardType.Decimal,
        helper = stringResource(R.string.appearance_allowed_range, key.minimum.toString(), key.maximum.toString()))
}
