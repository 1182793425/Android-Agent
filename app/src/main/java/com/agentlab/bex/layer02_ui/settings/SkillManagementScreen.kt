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

/** 手动与对话创建的技能共用此管理页和持久化列表，按技能 ID 保留行状态。 */
@Composable
internal fun SkillManagementScreen(snapshot: ChatSnapshot, runtime: ExecutionRuntime, onBack: () -> Unit,
    active: Boolean, prepareEditor: Boolean) {
    val listState = rememberLazyListState()
    val editorState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val skills = remember(snapshot.settings.capabilities) { snapshot.settings.capabilities.filter { it.type == CapabilityType.SKILL } }
    var editorOpen by remember { mutableStateOf(false) }
    var editorSettled by remember { mutableStateOf(false) }
    var editorPrepared by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf(false) }
    var draft by remember { mutableStateOf(CapabilityConfig(type = CapabilityType.SKILL)) }
    var exists by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var session by remember { mutableStateOf(UUID.randomUUID().toString()) }
    LaunchedEffect(prepareEditor) { if (prepareEditor) editorPrepared = true }
    val closeEditor = {
        runtime.cancelCapabilityInspection()
        focus.clearFocus(); keyboard?.hide(); editorSettled = false; editorOpen = false
    }
    val openEditor: (CapabilityConfig?) -> Unit = { skill ->
        if (active && !editorOpen && !opening) {
            runtime.cancelCapabilityInspection()
            opening = true; exists = skill != null
            val initial = skill ?: CapabilityConfig(type = CapabilityType.SKILL, enabled = true)
            draft = if (skill == null) initial.copy(operation = "skill_" + initial.id.take(8)) else initial
            session = UUID.randomUUID().toString(); editorPrepared = true
            scope.launch { try { editorState.scrollToItem(0); editorOpen = true } finally { opening = false } }
        }
    }
    BackHandler(enabled = active && editorOpen, onBack = closeEditor)
    Box(Modifier.fillMaxSize()) {
        BexRetainedPage(editorOpen && editorSettled, Modifier.fillMaxSize()) {
            SettingsListFrame(stringResource(R.string.skill_management), onBack, listState, active = active && !editorOpen,
                footer = {
                    BexButton({ openEditor(null) }, Modifier.fillMaxWidth().padding(BexStyle.lg),
                        enabled = active && !editorOpen && !snapshot.savingSettings) {
                        BexIcon(R.drawable.ic_add, null)
                        Spacer(Modifier.width(BexStyle.sm))
                        BexText(stringResource(R.string.skill_add))
                    }
                }) {
                if (skills.isEmpty()) item(key = "empty", contentType = "help") { BexFormHint(stringResource(R.string.skill_empty)) }
                items(skills, key = { it.id }, contentType = { "skill" }) { skill ->
                    SettingsGroup {
                        BexToggleRow(skill.name, skill.enabled, { runtime.setCapabilityEnabled(skill.id, it) },
                            enabled = active && !editorOpen && !snapshot.savingSettings,
                            busy = CapabilitySettingKey.custom(skill.id) in snapshot.pendingCapabilitySettings)
                        BexMenuItem(stringResource(R.string.capability_edit), { openEditor(skill) }, subtitle = skill.description,
                            enabled = active && !editorOpen && !snapshot.savingSettings)
                    }
                }
                snapshot.failure?.let { failure ->
                    item(key = "failure", contentType = "status") { BexFormHint(stringResource(failureText(failure)), color = BexTheme.colors.error) }
                }
                item(key = "help", contentType = "help") {
                    BexFormHint(stringResource(if (snapshot.settings.capabilityEnabled(CapabilityType.SKILL))
                        R.string.skill_management_help else R.string.skill_category_disabled))
                }
            }
        }
        BexPageOverlay(visible = editorOpen, onBack = closeEditor, backEnabled = active, keepComposed = editorPrepared,
            onOpened = { editorSettled = true }, onClosed = { editorSettled = false; deleting = false }) {
            CapabilityEditorPage(draft, snapshot, runtime, editorState, active && editorOpen, exists, session, session,
                stringResource(R.string.capability_skill), { runtime.cancelCapabilityInspection(); draft = it }, closeEditor, { deleting = true })
        }
    }
    if (deleting) BexConfirm(stringResource(R.string.capability_delete_title), stringResource(R.string.capability_delete_body),
        stringResource(R.string.delete), stringResource(R.string.cancel), onConfirm = {
            runtime.deleteCapability(draft.id) { deleting = false; closeEditor() }
        }, onDismiss = { deleting = false })
}
