package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer05_common.model.*

/** 业务层只组装插槽与菜单，统一布局、尺寸、点击态和选项样式由组件库负责。 */
@Composable
internal fun ChatInput(
    inputState: TextFieldState, menuState: BexMenuState, focusRequester: FocusRequester, onSend: (String) -> Unit,
    sendingEnabled: Boolean, settings: AiSettings, selectionEnabled: Boolean,
    onModel: (String, String) -> Unit, onThinking: (ThinkingEffort) -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
) {
    val close = remember(menuState) { { menuState.dismiss() } }
    val menus = chatMenus(settings, selectionEnabled, onModel, onThinking, close, menuState::navigate)
    val modelMenu = menus.first { it.id == MODELS }
    val backInMenu = {
        if (menuState.current?.id?.startsWith("$MODELS/") == true) menuState.navigate(modelMenu) else close()
    }
    BexBackHandler {
        if (menuState.current != null) { backInMenu(); true } else false
    }
    LaunchedEffect(interactive) { if (!interactive) menuState.reset() }
    val thinking = stringResource(thinkingLabel(settings.thinking))
    val actionsExpanded = menuState.isRequested(ACTIONS)
    val thinkingExpanded = menuState.isRequested(THINKING)
    val modelsExpanded = menuState.isRequestedGroup(MODELS)
    BexComposer(
        modifier = modifier,
        editor = { BexMessageEditor(inputState, focusRequester, stringResource(R.string.chat_input_hint)) },
        leading = {
            BexCircleButton({ menuState.toggle(menus.first { it.id == ACTIONS }) },
                stringResource(if (actionsExpanded) R.string.collapse_actions else R.string.input_actions), expanded = actionsExpanded) {
                BexAnimatedMenuIcon(BexMenuIconKind.ADD, actionsExpanded)
            }
            BexToolButton(onClick = { menuState.toggle(menus.first { it.id == THINKING }) },
                description = stringResource(R.string.thinking_control, thinking), enabled = selectionEnabled, expanded = thinkingExpanded) {
                BexText(thinking, style = BexTheme.control)
                Spacer(Modifier.width(BexStyle.xs))
                BexAnimatedMenuIcon(BexMenuIconKind.CHEVRON, thinkingExpanded)
            }
        },
        trailing = {
            BexCircleButton({ if (menuState.isRequestedGroup(MODELS)) close() else menuState.toggle(modelMenu) },
                if (settings.apiKey.isBlank()) stringResource(R.string.chat_model_disconnected) else
                    settings.profiles.firstOrNull { it.id == settings.selectedProfileId }?.connectionName().orEmpty() + " · " + settings.model, expanded = modelsExpanded) {
                BexIcon(R.drawable.ic_model,
                    null, tint = if (settings.apiKey.isBlank()) BexTheme.colors.muted else BexTheme.colors.brand)
            }
            SendButton(inputState, sendingEnabled, onSend)
        },
        popup = { width ->
            val menu = menuState.current
            if (menu != null) key(menu.id) {
                BexInputMenu(width, expanded = menuState.expanded, dismissOnClickOutside = false, onDismiss = backInMenu, onExited = { menuState.exited(menu.id) },
                    lazyContent = menu.lazyContent?.let { entries -> {
                        item(key = "menu_heading", contentType = "heading") { BexMenuHeading(menu.title) }
                        entries.invoke(this)
                    } }) {
                    BexMenuHeading(menu.title)
                    menu.content(this)
                }
            }
        },
    )
}

private const val ACTIONS = "actions"
private const val MODELS = "models"
private const val THINKING = "thinking"

/** 菜单注册表：添加或调整选项仅修改各内容插槽，不改输入容器。 */
@Composable
private fun chatMenus(
    settings: AiSettings, enabled: Boolean, onModel: (String, String) -> Unit,
    onThinking: (ThinkingEffort) -> Unit, close: () -> Unit, navigate: (BexComposerMenu) -> Unit,
): List<BexComposerMenu> {
    val connectionTitle = stringResource(R.string.choose_connection)
    val emptyLabel = stringResource(R.string.no_models_cached)
    val arrowRotation = BexMotion.chevronRotation
    lateinit var connections: BexComposerMenu
    connections = BexComposerMenu(MODELS, connectionTitle, lazyContent = {
        if (settings.profiles.isEmpty()) item(key = "empty", contentType = "empty") {
            BexMenuItem(stringResource(R.string.chat_model_disconnected), {}, enabled = false)
        }
        items(settings.profiles, key = { "connection:${it.id}" }, contentType = { "connection" }) { connection ->
            BexMenuItem(connection.connectionName(), {
                navigate(connectionModelsMenu(settings, connection, enabled, onModel, close, navigate, connections, connectionTitle, emptyLabel))
            }, subtitle = connection.baseUrl, selected = connection.id == settings.selectedProfileId, enabled = enabled,
                trailing = { BexIcon(R.drawable.ic_chevron_left, null, Modifier.graphicsLayer { rotationZ = arrowRotation }) })
        }
    }) {}
    return listOf(
        BexComposerMenu(ACTIONS, stringResource(R.string.input_actions)) {
            BexMenuItem(stringResource(R.string.action_file), {}, enabled = false,
                subtitle = stringResource(R.string.coming_soon), leading = { BexIcon(R.drawable.ic_file, null, tint = BexTheme.colors.muted) })
            BexMenuItem(stringResource(R.string.action_folder), {}, enabled = false,
                subtitle = stringResource(R.string.coming_soon), leading = { BexIcon(R.drawable.ic_folder, null, tint = BexTheme.colors.muted) })
        },
        connections,
        BexComposerMenu(THINKING, stringResource(R.string.thinking_title)) {
            settings.thinkingOptions().forEach { effort ->
                BexMenuItem(stringResource(thinkingLabel(effort)), onClick = { if (effort != settings.thinking) { onThinking(effort); close() } },
                    selected = settings.thinking == effort, enabled = enabled)
            }
        },
    )
}

/** Reuse the same popup surface and transition, replacing only the visible menu level. */
private fun connectionModelsMenu(settings: AiSettings, connection: ModelProfile, enabled: Boolean,
    onModel: (String, String) -> Unit, close: () -> Unit, navigate: (BexComposerMenu) -> Unit,
    parent: BexComposerMenu, backTitle: String, emptyLabel: String): BexComposerMenu {
    val models = settings.modelsForConnection(connection)
    return BexComposerMenu("$MODELS/${connection.id}", connection.connectionName(), lazyContent = {
        item(key = "back", contentType = "navigation") {
            BexMenuItem(backTitle, { navigate(parent) }, leading = { BexIcon(R.drawable.ic_chevron_left, null) })
        }
        if (models.isEmpty()) item(key = "empty", contentType = "empty") { BexMenuItem(emptyLabel, {}, enabled = false) }
        items(models, key = { "model:${it.id}" }, contentType = { "model" }) { model ->
            val selected = settings.selectedProfileId == connection.id && connection.model == model.id
            BexMenuItem(model.id, {
                if (!selected) { onModel(connection.id, model.id); close() }
            }, selected = selected, enabled = enabled)
        }
    }) {}
}

internal fun thinkingLabel(effort: ThinkingEffort): Int = when (effort) {
    ThinkingEffort.OFF -> R.string.thinking_off
    ThinkingEffort.ON -> R.string.thinking_on
    ThinkingEffort.MINIMAL -> R.string.thinking_minimal
    ThinkingEffort.MEDIUM -> R.string.thinking_medium
    ThinkingEffort.XHIGH -> R.string.thinking_xhigh
    ThinkingEffort.LOW -> R.string.thinking_low
    ThinkingEffort.HIGH -> R.string.thinking_high
    ThinkingEffort.MAX -> R.string.thinking_max
}

@Composable
private fun SendButton(state: TextFieldState, enabled: Boolean, onSend: (String) -> Unit) {
    val hasText by remember(state) { derivedStateOf { state.text.isNotBlank() } }
    BexCircleButton(description = stringResource(R.string.chat_send), onClick = {
        val text = state.text.toString().trim()
        if (enabled && text.isNotEmpty()) { onSend(text); state.clearText() }
    }, enabled = enabled && hasText, filled = true) {
        BexIcon(R.drawable.ic_arrow_upward, null, tint = BexTheme.colors.onAccent)
    }
}
