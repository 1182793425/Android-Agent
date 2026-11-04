package com.agentlab.bex.layer02_ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.agentlab.bex.R
import com.agentlab.bex.layer01_execution.ExecutionRuntime
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer02_ui.failureText
import com.agentlab.bex.layer05_common.model.*
import java.util.UUID
import kotlinx.coroutines.launch

@Stable
private class ModelDraft {
    var profile by mutableStateOf(ModelProfile())
        private set
    var token by mutableStateOf(UUID.randomUUID().toString())
        private set
    var models by mutableStateOf<List<RemoteModel>>(emptyList())
        private set
    var connected by mutableStateOf<Boolean?>(null)
    var failure by mutableStateOf<ChatFailure?>(null)
    var name by mutableStateOf("")
        private set
    private var nameEdited = false
    var custom by mutableStateOf(false)
        private set
    fun reset(initial: ModelProfile, isCustom: Boolean, cached: List<RemoteModel>, nameEdited: Boolean = false) {
        this.nameEdited = nameEdited
        name = initial.connectionName()
        custom = isCustom
        models = cached
        val selected = cached.firstOrNull { it.id == initial.model } ?: cached.firstOrNull().takeIf { initial.model.isBlank() }
        val connection = initial.copy(name = initial.connectionName())
        profile = selected?.let { connection.withModel(it) } ?: connection
        token = UUID.randomUUID().toString()
        failure = null
        connected = selected?.checkedAt?.let { it > 0L }
    }
    fun rename(value: String) { name = value; nameEdited = true }
    fun forSave(): ModelProfile = profile.copy(name = name)
    fun changeProvider(initial: ModelProfile, isCustom: Boolean, cached: List<RemoteModel>) {
        val edited = nameEdited
        reset(if (edited) initial.copy(name = name) else initial, isCustom, cached, edited)
    }
    fun editConnection(value: ModelProfile) {
        profile = value.copy(model = "", reasoning = ReasoningSupport.UNKNOWN, capabilitySource = CapabilitySource.UNKNOWN,
            thinkingEfforts = null, explicitOff = false)
        models = emptyList()
        token = UUID.randomUUID().toString()
        connected = null; failure = null
    }
    fun apply(result: ProfileInspection) {
        if (result.token != token || result.busy) return
        failure = result.failure; connected = result.connected
        if (result.models.isNotEmpty()) models = result.models
        result.selectedModel?.let { model ->
            if (model.checkedAt > 0L) models = models.map { if (it.id == model.id) model else it }
            val selected = if (result.action == InspectionAction.CONNECTION && profile.model.isNotBlank())
                models.firstOrNull { it.id == profile.model } ?: model else model
            profile = profile.withModel(selected)
        }
    }

}

/** Stable editor host, precomposed after the list entry animation, retained across edits. */
@Composable
internal fun ModelManagementScreen(snapshot: ChatSnapshot, runtime: ExecutionRuntime, onBack: () -> Unit,
    active: Boolean, prepareEditor: Boolean = false) {
    var editorOpen by remember { mutableStateOf(false) }
    var editorSettled by remember { mutableStateOf(false) }
    var editorPrepared by remember { mutableStateOf(false) }
    val draft = remember { ModelDraft() }
    var editingId by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val editorScroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    var opening by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(prepareEditor) { if (prepareEditor) editorPrepared = true }
    val closeEditor = { focus.clearFocus(); keyboard?.hide(); editorSettled = false; editorOpen = false }
    val openEditor: (ModelProfile?) -> Unit = { existing ->
        if (!editorOpen && !opening) {
            opening = true
            val preset = runtime.presets.first()
            val initial = existing ?: ModelProfile(name = preset.name, providerId = preset.id, baseUrl = preset.baseUrl, dialect = preset.dialect)
            draft.reset(initial, runtime.presets.none { it.id == initial.providerId && it.baseUrl == initial.baseUrl && it.dialect == initial.dialect }, snapshot.settings.cachedModels(initial), nameEdited = existing != null)
            editingId = existing?.id
            editorPrepared = true
            // Reset the retained page before it becomes visible, rather than during the entry animation.
            scope.launch {
                try { editorScroll.scrollTo(0); editorOpen = true } finally { opening = false }
            }
        }
    }
    BackHandler(enabled = active && editorOpen, onBack = closeEditor)
    Box(Modifier.fillMaxSize()) {
        BexRetainedPage(editorOpen && editorSettled, Modifier.fillMaxSize()) {
            ModelProfileList(snapshot, onBack, { openEditor(null) }, { openEditor(it) })
        }
        BexPageOverlay(visible = editorOpen, onBack = closeEditor, backEnabled = active,
            keepComposed = editorPrepared, onOpened = { editorSettled = true }, onClosed = { editorSettled = false; deleting = false }) {
            ModelEditorPage(draft, snapshot, runtime, editingId != null, active && editorOpen, editorScroll,
                closeEditor, onDelete = { deleting = true })
        }
    }
    if (deleting) BexConfirm(stringResource(R.string.delete_profile_title), stringResource(R.string.delete_profile_body),
        stringResource(R.string.delete), stringResource(R.string.cancel), onConfirm = {
            editingId?.let { id -> runtime.deleteProfile(id) { deleting = false; closeEditor() } }
        }, onDismiss = { deleting = false })
}

@Composable
private fun ModelProfileList(snapshot: ChatSnapshot, onBack: () -> Unit, onAdd: () -> Unit, onEdit: (ModelProfile) -> Unit) {
    BexPanel(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding()) {
            BexSettingsHeader(stringResource(R.string.connection_settings), onBack)
            BexButton(onAdd, Modifier.fillMaxWidth().padding(horizontal = BexStyle.lg), enabled = !snapshot.savingSettings) {
                BexIcon(R.drawable.ic_add, null)
                Spacer(Modifier.width(BexStyle.sm))
                BexText(stringResource(R.string.add_model_profile))
            }
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(BexStyle.lg)) {
                if (snapshot.settings.profiles.isEmpty()) item { BexText(stringResource(R.string.no_model_profiles), color = BexTheme.colors.muted) }
                items(snapshot.settings.profiles, key = { it.id }, contentType = { "profile" }) { profile ->
                    BexMenuItem(profile.connectionName(), { onEdit(profile) }, subtitle = profile.baseUrl,
                        selected = snapshot.settings.selectedProfileId == profile.id)
                }
            }
            snapshot.failure?.let { BexText(stringResource(failureText(it)), Modifier.padding(BexStyle.lg), color = BexTheme.colors.error) }
        }
    }
}

@Composable
private fun ModelEditorPage(draft: ModelDraft, snapshot: ChatSnapshot, runtime: ExecutionRuntime, exists: Boolean,
    active: Boolean, scroll: androidx.compose.foundation.ScrollState, onBack: () -> Unit, onDelete: () -> Unit) {
    val busy = snapshot.inspection.busy && snapshot.inspection.token == draft.token
    val canSave by remember(draft) { derivedStateOf { draft.name.isNotBlank() && draft.profile.model.isNotBlank() } }
    // Inspect results are applied once to this draft; no token or large list rebuilding on animation frames.
    LaunchedEffect(snapshot.inspection, draft.token) { draft.apply(snapshot.inspection) }
    SettingsFrame(stringResource(if (exists) R.string.edit_model_profile else R.string.add_model_profile), onBack, scroll,
        footer = {
            Row(Modifier.fillMaxWidth().padding(BexStyle.lg), horizontalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                BexButton({ runtime.saveProfile(draft.forSave()) { onBack() } }, Modifier.weight(1f),
                    enabled = active && !snapshot.savingSettings && !busy && canSave, filled = true) {
                    BexText(stringResource(R.string.save), color = BexTheme.colors.onAccent)
                }
                BexButton(onDelete, Modifier.weight(1f), enabled = active && exists && !snapshot.savingSettings && !busy, selected = true) {
                    BexText(stringResource(R.string.delete), color = BexTheme.colors.error)
                }
            }
        }) {
        ModelEditor(draft, snapshot, runtime, active, busy)
        snapshot.failure?.let { BexText(stringResource(failureText(it)), color = BexTheme.colors.error) }
    }
}

@Composable
private fun ModelEditor(draft: ModelDraft, snapshot: ChatSnapshot, runtime: ExecutionRuntime, active: Boolean, busy: Boolean) {
    val profile = draft.profile
    val customLabel = stringResource(R.string.custom_provider)
    val presets = runtime.presets
    val providerChoices = remember(presets, customLabel) { presets.map { BexChoice(it.id, it.name) } + BexChoice("custom", customLabel) }
    val selectedProvider = if (draft.custom) "custom" else profile.providerId
    val providerName = if (draft.custom) customLabel else presets.firstOrNull { it.id == profile.providerId }?.name.orEmpty()
    ConnectionNameField(draft)
    BexDropdown(providerName, selectedProvider, providerChoices, { id ->
            val preset = presets.firstOrNull { it.id == id }
            val initial = if (preset == null) ModelProfile(id = profile.id, dialect = ReasoningDialect.OPENAI)
                else ModelProfile(id = profile.id, name = preset.name, providerId = preset.id, baseUrl = preset.baseUrl, dialect = preset.dialect)
            draft.changeProvider(initial, preset == null, snapshot.settings.cachedModels(initial))
        }, active = active, enabled = !busy, title = stringResource(R.string.provider_presets))
    if (draft.custom) {
        BexField(profile.providerId, { draft.editConnection(profile.copy(providerId = it)) }, stringResource(R.string.provider_identifier))
        BexField(profile.baseUrl, { draft.editConnection(profile.copy(baseUrl = it)) }, stringResource(R.string.base_url))
    }
    BexField(profile.apiKey, { draft.editConnection(profile.copy(apiKey = it)) }, stringResource(R.string.api_key), secret = true)
    BexButton({
        draft.failure = null; draft.connected = null
        runtime.inspectProfile(draft.profile, InspectionAction.CONNECTION, draft.token)
    }, Modifier.fillMaxWidth(), enabled = active && !busy && profile.apiKey.isNotBlank() && profile.baseUrl.isNotBlank(), filled = true) {
        BexText(stringResource(if (busy) R.string.testing_model_connection else R.string.test_connection), color = BexTheme.colors.onAccent)
    }
    if (active && busy) BexBusy()
    draft.failure?.let { BexText(stringResource(failureText(it)), color = BexTheme.colors.error) }
    if (draft.connected == true) BexText(stringResource(R.string.connection_success))
    if (draft.models.isNotEmpty()) BexText(stringResource(R.string.models_count, draft.models.size),
        style = BexTheme.caption, color = BexTheme.colors.muted)
    BexText(stringResource(R.string.combined_test_help), style = BexTheme.caption, color = BexTheme.colors.muted)
}

/** Name editing does not invalidate connection tests or rebuild the rest of the form. */
@Composable
private fun ConnectionNameField(draft: ModelDraft) {
    BexField(draft.name, draft::rename, stringResource(R.string.profile_name))
}
