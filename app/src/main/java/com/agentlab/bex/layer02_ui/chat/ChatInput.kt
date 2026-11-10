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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.*

/** 业务层只组装插槽与菜单，统一布局、尺寸、点击态和选项样式由组件库负责。 */
@Composable
internal fun ChatInput(
    inputState: TextFieldState, menuState: BexMenuState, focusRequester: FocusRequester, onSend: (String) -> Unit,
    sendingEnabled: Boolean, settings: AiSettings, selectionEnabled: Boolean,
    onModel: (String, String) -> Unit, onThinking: (ThinkingEffort) -> Unit,
    onVoiceInput: () -> Unit,
    onPickFile: () -> Unit, onPickFolder: () -> Unit,
    onApprovalMode: (ApprovalMode) -> Unit, onReviewer: (String) -> Unit,
    approvalBusy: Boolean,
    onWebSearch: (Boolean) -> Unit, webSearchBusy: Boolean,
    responding: Boolean, onStop: () -> Unit,
    modifier: Modifier = Modifier,
    interactive: Boolean = true,
) {
    val close = remember(menuState) { { menuState.dismiss() } }
    val menus = chatMenus(settings, selectionEnabled, onModel, onThinking, onPickFile, onPickFolder, onVoiceInput, onApprovalMode, onReviewer, approvalBusy, close, menuState::navigate)
    val modelMenu = menus.first { it.id == MODELS }
    val backInMenu = {
        if (menuState.current?.id?.startsWith("$MODELS/") == true) menuState.navigate(modelMenu) else close()
    }
    BexBackHandler {
        if (menuState.current != null) { backInMenu(); true } else false
    }
    LaunchedEffect(interactive) { if (!interactive) menuState.reset() }
    val actionsExpanded = menuState.isRequested(ACTIONS)
    val approvalExpanded = menuState.isRequested("approval")
    val modelsExpanded = menuState.isRequestedGroup(MODELS)
    val selectedConnection = settings.profiles.firstOrNull { it.id == settings.selectedProfileId }
    val webEnabled = settings.webSearchAndReadEnabled && settings.capabilityEnabled(CapabilityType.FUNCTION_CALL) && settings.webSearch.selected?.tested == true
    val webState = stringResource(if (webEnabled) R.string.web_search_enabled else R.string.web_search_disabled)
    var webNotice by remember { mutableStateOf<Int?>(null) }
    BexComposer(
        modifier = modifier,
        editor = { BexMessageEditor(inputState, focusRequester, stringResource(R.string.chat_input_hint)) },
        leading = {
            BexToolButton(onClick = { menuState.toggle(menus.first { it.id == "approval" }) },
                description = stringResource(R.string.approval_title), compact = true, expanded = approvalExpanded, enabled = interactive && !approvalBusy, busy = approvalBusy) {
                BexText(stringResource(approvalModeLabel(settings.approvalMode)), style = BexTheme.control)
            }
            BexCircleButton({ menuState.toggle(menus.first { it.id == ACTIONS }) },
                stringResource(if (actionsExpanded) R.string.collapse_actions else R.string.input_actions), expanded = actionsExpanded, compact = true) {
                BexAnimatedMenuIcon(BexMenuIconKind.ADD, actionsExpanded)
            }
            BexToolButton(onClick = {
                close()
                when {
                    webEnabled -> onWebSearch(false)
                    !settings.capabilityEnabled(CapabilityType.FUNCTION_CALL) -> webNotice = R.string.web_search_type_required
                    settings.webSearch.selected?.tested != true -> webNotice = R.string.web_search_setup_required
                    else -> onWebSearch(true)
                }
            }, description = stringResource(R.string.web_search), enabled = interactive && selectionEnabled,
                filled = webEnabled, busy = webSearchBusy, compact = true,
                modifier = Modifier.semantics { selected = webEnabled; stateDescription = webState }) {
                BexIcon(R.drawable.ic_globe, null, tint = if (webEnabled) BexTheme.colors.onAccent else BexTheme.colors.muted)
            }
        },
        trailing = {
            BexCircleButton({ if (menuState.isRequestedGroup(MODELS)) close() else menuState.toggle(modelMenu) },
                if (settings.apiKey.isBlank()) stringResource(R.string.chat_model_disconnected) else
                    settings.profiles.firstOrNull { it.id == settings.selectedProfileId }?.connectionName().orEmpty() + " · " + settings.model,
                expanded = modelsExpanded, compact = true) {
                BexModelLogo(selectedConnection?.providerId.orEmpty(),
                    modelId = if (settings.apiKey.isBlank()) "" else settings.model,
                    logoKey = selectedConnection?.logoKey.orEmpty(), fillContainer = true)
            }
            if (responding) BexCircleButton(onStop, stringResource(R.string.chat_stop),
                enabled = interactive, filled = true, compact = true) {
                BexIcon(R.drawable.ic_stop, null, tint = BexTheme.colors.onAccent)
            } else SendButton(inputState, sendingEnabled, onSend)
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
    webNotice?.let { message ->
        BexInfoDialog(stringResource(R.string.web_search), stringResource(message), stringResource(R.string.close),
            onDismiss = { webNotice = null })
    }
}

private const val ACTIONS = "actions"
private const val MODELS = "models"
private const val THINKING = "thinking"

/** 菜单注册表：添加或调整选项仅修改各内容插槽，不改输入容器。 */
@Composable
private fun chatMenus(
    settings: AiSettings, enabled: Boolean, onModel: (String, String) -> Unit,
    onThinking: (ThinkingEffort) -> Unit, onPickFile: () -> Unit, onPickFolder: () -> Unit, onVoiceInput: () -> Unit, onApprovalMode: (ApprovalMode) -> Unit, onReviewer: (String) -> Unit, approvalBusy: Boolean, close: () -> Unit, navigate: (BexComposerMenu) -> Unit,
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
                leading = { BexModelLogo(connection.providerId, logoKey = connection.logoKey) },
                trailing = { BexIcon(R.drawable.ic_chevron_left, null, Modifier.graphicsLayer { rotationZ = arrowRotation }) })
        }
    }) {}
    val thinkingMenu = BexComposerMenu(THINKING, stringResource(R.string.thinking_title)) {
        settings.thinkingOptions().forEach { effort ->
            BexMenuItem(stringResource(thinkingLabel(effort)), { onThinking(effort); close() }, selected = settings.thinking == effort, enabled = enabled)
        }
    }
    return listOf(
        BexComposerMenu("approval", stringResource(R.string.approval_title)) {
            ApprovalMode.entries.forEach { mode ->
                BexMenuItem(stringResource(approvalModeLabel(mode)), { onApprovalMode(mode); close() }, selected = settings.approvalMode == mode, enabled = !approvalBusy)
            }
            if (settings.approvalMode == ApprovalMode.REVIEW) settings.profiles.forEach { profile ->
                BexMenuItem(profile.connectionName(), { onReviewer(profile.id); close() }, subtitle = stringResource(R.string.approval_reviewer_label), selected = settings.approvalReviewerId == profile.id, enabled = !approvalBusy)
            }
        },
        BexComposerMenu(ACTIONS, stringResource(R.string.input_actions)) {
            BexMenuItem(stringResource(R.string.thinking_title), { navigate(thinkingMenu) }, subtitle = stringResource(thinkingLabel(settings.thinking)), enabled = enabled)
            BexMenuItem(stringResource(R.string.voice_input), { close(); onVoiceInput() }, enabled = enabled, leading = { BexIcon(R.drawable.ic_lightbulb, null) })
            BexMenuItem(stringResource(R.string.action_file), { close(); onPickFile() }, enabled = enabled, leading = { BexIcon(R.drawable.ic_file, null, tint = BexTheme.colors.muted) })
            BexMenuItem(stringResource(R.string.action_folder), { close(); onPickFolder() }, enabled = enabled, leading = { BexIcon(R.drawable.ic_folder, null, tint = BexTheme.colors.muted) })
        },
        connections,
        thinkingMenu,
    )
}

/** 复用同一浮层和过渡，只替换当前可见的菜单层级。 */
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
            }, selected = selected, enabled = enabled,
                leading = { BexModelLogo(connection.providerId, model.id, connection.logoKey) })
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
    }, enabled = enabled && hasText, filled = true, compact = true) {
        BexIcon(R.drawable.ic_arrow_upward, null, tint = BexTheme.colors.onAccent)
    }
}

internal fun approvalModeLabel(mode: ApprovalMode): Int = when (mode) {
    ApprovalMode.ASK -> R.string.approval_ask
    ApprovalMode.REVIEW -> R.string.approval_review
    ApprovalMode.ALLOW -> R.string.approval_allow
}
