package com.agentlab.bex.layer02_ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer01_execution.ExecutionRuntime
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer02_ui.failureText
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.launch
import java.util.UUID

/** 能力管理宿主持有列表和编辑草稿，关闭编辑器后保留底页与滚动状态。 */
@Composable
internal fun CapabilityManagementScreen(snapshot: ChatSnapshot, runtime: ExecutionRuntime, onBack: () -> Unit,
    active: Boolean, prepareEditor: Boolean) {
    val labels = mapOf(CapabilityType.FUNCTION_CALL to stringResource(R.string.capability_function),
        CapabilityType.MCP to stringResource(R.string.capability_mcp), CapabilityType.SKILL to stringResource(R.string.capability_skill))
    val listState = rememberLazyListState()
    val editorState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var draft by remember { mutableStateOf(CapabilityConfig(type = CapabilityType.MCP)) }
    var webEditor by remember { mutableStateOf(false) }
    var editorOpen by remember { mutableStateOf(false) }
    var editorPrepared by remember { mutableStateOf(false) }
    var editorSettled by remember { mutableStateOf(false) }
    var skillsOpen by remember { mutableStateOf(false) }
    var skillsSettled by remember { mutableStateOf(false) }
    var skillsPrepared by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf(false) }
    var exists by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var token by remember { mutableStateOf(UUID.randomUUID().toString()) }
    var editorSession by remember { mutableStateOf(UUID.randomUUID().toString()) }
    LaunchedEffect(prepareEditor) { if (prepareEditor) { editorPrepared = true; skillsPrepared = true } }
    val rootInteractive = active && !editorOpen && !skillsOpen
    val closeEditor = {
        runtime.cancelCapabilityInspection(); runtime.cancelWebInspection(); focus.clearFocus(); keyboard?.hide()
        editorSettled = false; editorOpen = false
    }
    val openEditor: (CapabilityConfig?, Boolean) -> Unit = { config, web ->
        if (rootInteractive && !opening) {
            opening = true; runtime.cancelCapabilityInspection()
            webEditor = web; exists = config != null; token = UUID.randomUUID().toString()
            editorSession = UUID.randomUUID().toString()
            draft = config ?: CapabilityConfig(type = CapabilityType.MCP)
            editorPrepared = true
            scope.launch { try { editorState.scrollToItem(0); editorOpen = true } finally { opening = false } }
        }
    }
    val edit: (CapabilityConfig) -> Unit = { next ->
        runtime.cancelCapabilityInspection(); token = UUID.randomUUID().toString()
        draft = if (next.endpoint != draft.endpoint || next.headers != draft.headers) next.copy(operations = emptyList()) else next
    }
    val inspection = snapshot.capabilityInspection
    LaunchedEffect(inspection, token) {
        if (inspection.token == token && inspection.success && draft.type == CapabilityType.MCP)
            draft = draft.copy(operations = inspection.operations)
    }
    BackHandler(enabled = active && editorOpen, onBack = closeEditor)
    Box(Modifier.fillMaxSize()) {
        BexRetainedPage(editorOpen && editorSettled || skillsOpen && skillsSettled, Modifier.fillMaxSize()) {
            SettingsListFrame(stringResource(R.string.capability_management), onBack, listState,
                active = rootInteractive) {
                CapabilityType.entries.forEach { type ->
                    item(key = "type:$type", contentType = "section") {
                        SettingsGroup {
                            BexToggleRow(labels.getValue(type), snapshot.settings.capabilityEnabled(type),
                                { runtime.setCapabilityType(type, it) }, enabled = rootInteractive && !snapshot.savingSettings,
                                busy = CapabilitySettingKey.type(type) in snapshot.pendingCapabilitySettings)
                            if (type == CapabilityType.FUNCTION_CALL) {
                                BexMenuItem(stringResource(R.string.capability_web_settings), { openEditor(null, true) },
                                    enabled = rootInteractive && !snapshot.savingSettings)
                                BexToggleRow(stringResource(R.string.capability_search_apps), snapshot.settings.searchAppsEnabled,
                                    runtime::setSearchApps, enabled = rootInteractive,
                                    busy = CapabilitySettingKey.SEARCH_APPS in snapshot.pendingCapabilitySettings)
                                BexToggleRow(stringResource(R.string.capability_open_app), snapshot.settings.openAppsEnabled,
                                    runtime::setOpenApps, enabled = rootInteractive,
                                    busy = CapabilitySettingKey.OPEN_APP in snapshot.pendingCapabilitySettings)
                                BexToggleRow(stringResource(R.string.capability_alarm), snapshot.settings.alarmEnabled,
                                    runtime::setAlarm, enabled = rootInteractive,
                                    busy = CapabilitySettingKey.ALARM in snapshot.pendingCapabilitySettings)
                                BexToggleRow(stringResource(R.string.capability_calendar), snapshot.settings.calendarEnabled,
                                    runtime::setCalendar, enabled = rootInteractive,
                                    busy = CapabilitySettingKey.CALENDAR in snapshot.pendingCapabilitySettings)
                                BexToggleRow(stringResource(R.string.capability_commandline), snapshot.settings.commandLineEnabled,
                                    runtime::setCommandLine, enabled = rootInteractive && !snapshot.savingSettings,
                                    busy = CapabilitySettingKey.COMMAND_LINE in snapshot.pendingCapabilitySettings)
                                BexToggleRow(stringResource(R.string.capability_create_skill), snapshot.settings.skillCreationEnabled,
                                    runtime::setSkillCreation, enabled = rootInteractive && !snapshot.savingSettings,
                                    busy = CapabilitySettingKey.CREATE_SKILL in snapshot.pendingCapabilitySettings)
                                BexToggleRow(stringResource(R.string.capability_delete_skill), snapshot.settings.skillDeletionEnabled,
                                    runtime::setSkillDeletion, enabled = rootInteractive && !snapshot.savingSettings,
                                    busy = CapabilitySettingKey.DELETE_SKILL in snapshot.pendingCapabilitySettings)
                            }
                            if (type == CapabilityType.SKILL) BexMenuItem(stringResource(R.string.skill_management), {
                                runtime.cancelCapabilityInspection()
                                skillsPrepared = true; skillsOpen = true
                            }, subtitle = stringResource(R.string.skill_count, snapshot.settings.capabilities.count { it.type == CapabilityType.SKILL }),
                                enabled = rootInteractive && !snapshot.savingSettings)
                            if (type == CapabilityType.MCP) BexMenuItem(stringResource(R.string.capability_add, labels.getValue(type)), {
                                openEditor(CapabilityConfig(type = CapabilityType.MCP), false)
                                exists = false
                            }, enabled = rootInteractive && !snapshot.savingSettings)
                        }
                    }
                    items(snapshot.settings.capabilities.filter { it.type == type && it.type == CapabilityType.MCP }, key = { it.id }, contentType = { "capability" }) { config ->
                        SettingsGroup(config.name) {
                            BexToggleRow(stringResource(R.string.capability_enabled), config.enabled,
                                { runtime.setCapabilityEnabled(config.id, it) }, enabled = rootInteractive && !snapshot.savingSettings,
                                busy = CapabilitySettingKey.custom(config.id) in snapshot.pendingCapabilitySettings)
                            BexMenuItem(stringResource(R.string.capability_edit), { openEditor(config, false) },
                                subtitle = if (type == CapabilityType.MCP) stringResource(R.string.capability_tool_count, config.operations.size)
                                    else config.description, enabled = rootInteractive && !snapshot.savingSettings)
                        }
                    }
                }
                snapshot.failure?.let { failure ->
                    item(key = "failure", contentType = "status") {
                        BexFormHint(stringResource(failureText(failure)), color = BexTheme.colors.error)
                    }
                }
                item(key = "help", contentType = "help") { BexFormHint(stringResource(R.string.capability_management_help)) }
            }
        }
        BexPageOverlay(visible = editorOpen, onBack = closeEditor, backEnabled = active,
            keepComposed = editorPrepared, onOpened = { editorSettled = true }, onClosed = { editorSettled = false }) {
            if (webEditor) {
                WebSearchSettingsPage(snapshot, runtime, editorState, active && editorOpen, editorSession, closeEditor)
            } else {
                CapabilityEditorPage(draft, snapshot, runtime, editorState, active && editorOpen, exists, token, editorSession,
                    labels.getValue(draft.type), edit, closeEditor, { deleting = true })
            }
        }
        BexPageOverlay(visible = skillsOpen, onBack = { skillsOpen = false; skillsSettled = false }, backEnabled = active,
            keepComposed = skillsPrepared, onOpened = { skillsSettled = true }, onClosed = { skillsSettled = false }) {
            SkillManagementScreen(snapshot, runtime, onBack = { skillsOpen = false; skillsSettled = false },
                active = active && skillsOpen, prepareEditor = skillsSettled)
        }
    }
    if (deleting) BexConfirm(stringResource(R.string.capability_delete_title), stringResource(R.string.capability_delete_body),
        stringResource(R.string.delete), stringResource(R.string.cancel), onConfirm = {
            runtime.deleteCapability(draft.id) { deleting = false; closeEditor() }
        }, onDismiss = { deleting = false })
}
