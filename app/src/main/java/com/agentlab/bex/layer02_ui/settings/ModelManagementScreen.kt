package com.agentlab.bex.layer02_ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import com.agentlab.bex.R
import com.agentlab.bex.layer01_execution.ExecutionRuntime
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer02_ui.failureText
import com.agentlab.bex.layer06_common.model.*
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
    var advancedExpanded by mutableStateOf(false)
    private var nameEdited = false
    var custom by mutableStateOf(false)
        private set
    fun reset(initial: ModelProfile, isCustom: Boolean, cached: List<RemoteModel>, nameEdited: Boolean = false) {
        this.nameEdited = nameEdited
        advancedExpanded = false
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
    /** 图标只修改外观，不清空模型目录或打断连接检测。 */
    fun selectLogo(key: String) { profile = profile.copy(logoKey = key) }
    fun forSave(): ModelProfile = profile.copy(name = name)
    fun changeProvider(initial: ModelProfile, isCustom: Boolean, cached: List<RemoteModel>) {
        val edited = nameEdited
        reset(if (edited) initial.copy(name = name) else initial, isCustom, cached, edited)
        if (isCustom) advancedExpanded = true
    }
    fun editConnection(value: ModelProfile) {
        profile = value.copy(reasoning = ReasoningSupport.UNKNOWN, capabilitySource = CapabilitySource.UNKNOWN,
            thinkingEfforts = null, explicitOff = false)
        models = emptyList()
        token = UUID.randomUUID().toString()
        connected = null; failure = null
    }
    fun selectTestModel(value: String) {
        val catalog = models
        editConnection(profile.copy(model = value))
        models = catalog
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

/** 稳定的编辑宿主，列表入场后预组合，反复编辑时保留表单状态。 */
@Composable
internal fun ModelManagementScreen(snapshot: ChatSnapshot, runtime: ExecutionRuntime, onBack: () -> Unit,
    active: Boolean, prepareEditor: Boolean = false) {
    var editorOpen by remember { mutableStateOf(false) }
    var editorSettled by remember { mutableStateOf(false) }
    var editorPrepared by remember { mutableStateOf(false) }
    val draft = remember { ModelDraft() }
    var editingId by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val editorScroll = rememberLazyListState()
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
            val initial = existing ?: ModelProfile(name = preset.name, providerId = preset.id, baseUrl = preset.baseUrl,
                dialect = preset.dialect, protocol = preset.protocol)
            draft.reset(initial, runtime.presets.none { it.id == initial.providerId && it.baseUrl == initial.baseUrl }, snapshot.settings.cachedModels(initial), nameEdited = existing != null)
            editingId = existing?.id
            editorPrepared = true
            // 在页面可见前恢复滚动位置，避免在入场动画中重置列表。
            scope.launch {
                try { editorScroll.scrollToItem(0); editorOpen = true } finally { opening = false }
            }
        }
    }
    BackHandler(enabled = active && editorOpen, onBack = closeEditor)
    Box(Modifier.fillMaxSize()) {
        BexRetainedPage(editorOpen && editorSettled, Modifier.fillMaxSize()) {
            ModelProfileList(snapshot, runtime, active && !editorOpen, onBack, { openEditor(null) }, { openEditor(it) })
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

/** 与搜索模型管理共用列表框架，统一选择器、连接行和底部主操作。 */
@Composable
private fun ModelProfileList(snapshot: ChatSnapshot, runtime: ExecutionRuntime, active: Boolean, onBack: () -> Unit, onAdd: () -> Unit, onEdit: (ModelProfile) -> Unit) {
    val listState = rememberLazyListState()
    val editable = active && !snapshot.savingSettings
    val options = snapshot.settings.profiles.flatMap { profile -> snapshot.settings.modelsForConnection(profile).map { model ->
        BexChoice(profile.id + ":" + model.id, profile.connectionName() + " / " + model.id)
    } }
    SettingsListFrame(stringResource(R.string.connection_settings), onBack, listState, active = active, footer = {
        BexButton(onAdd, Modifier.fillMaxWidth().padding(BexStyle.lg), enabled = editable, filled = true) {
            BexText(stringResource(R.string.add_model_profile), color = BexTheme.colors.onAccent)
        }
    }) {
        if (snapshot.settings.profiles.isEmpty()) item(key = "empty", contentType = "hint") {
            BexFormHint(stringResource(R.string.no_model_profiles))
        }
        if (options.isNotEmpty()) item(key = "default_model", contentType = "field") {
            val selected = snapshot.settings.selectedProfileId.orEmpty() + ":" + snapshot.settings.model
            BexDropdown(options.firstOrNull { it.id == selected }?.label.orEmpty(), selected, options, { value ->
                val profile = snapshot.settings.profiles.firstOrNull { value.startsWith(it.id + ":") }
                if (profile != null) runtime.setDefaultModel(profile.id, value.removePrefix(profile.id + ":"))
            }, active = active, enabled = editable, title = stringResource(R.string.default_model))
        }
        items(snapshot.settings.profiles, key = { it.id }, contentType = { "profile" }) { profile ->
            BexMenuItem(profile.connectionName(), { onEdit(profile) }, subtitle = profile.baseUrl,
                enabled = editable, leading = { BexModelLogo(profile.providerId, logoKey = profile.logoKey) })
        }
        item(key = "help", contentType = "hint") { BexFormHint(stringResource(R.string.model_management_help)) }
        snapshot.failure?.let { failure -> item(key = "failure", contentType = "status") {
            BexFormHint(stringResource(failureText(failure)), color = BexTheme.colors.error)
        } }
    }
}

/** 默认表单只保留连接必需信息；所有技术配置通过高级设置按需展开。 */
@Composable
private fun ModelEditorPage(draft: ModelDraft, snapshot: ChatSnapshot, runtime: ExecutionRuntime, exists: Boolean,
    active: Boolean, scroll: LazyListState, onBack: () -> Unit, onDelete: () -> Unit) {
    val busy = snapshot.inspection.busy && snapshot.inspection.token == draft.token
    val editable = active && !snapshot.savingSettings && !busy
    val canSave by remember(draft) { derivedStateOf {
        draft.name.isNotBlank() && draft.profile.model.isNotBlank() && draft.profile.apiKey.isNotBlank() && draft.profile.baseUrl.isNotBlank()
    } }
    LaunchedEffect(snapshot.inspection, draft.token) { draft.apply(snapshot.inspection) }
    SettingsListFrame(stringResource(if (exists) R.string.edit_model_profile else R.string.add_model_profile), onBack, scroll,
        active = active, footer = {
            Row(Modifier.fillMaxWidth().padding(BexStyle.lg), horizontalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                BexButton({ runtime.saveProfile(draft.forSave()) { onBack() } }, Modifier.weight(1f),
                    enabled = editable && canSave, filled = true) {
                    BexText(stringResource(R.string.save), color = BexTheme.colors.onAccent)
                }
                if (exists) BexButton(onDelete, Modifier.weight(1f), enabled = editable) {
                    BexText(stringResource(R.string.delete), color = BexTheme.colors.error)
                }
            }
        }) {
        item(key = "name", contentType = "field") {
            BexField(draft.name, draft::rename, stringResource(R.string.profile_name), enabled = editable)
        }
        item(key = "provider", contentType = "field") { ConnectionProviderField(draft, runtime, active, editable) }
        item(key = "key", contentType = "field") {
            BexField(draft.profile.apiKey, { draft.editConnection(draft.profile.copy(apiKey = it)) },
                stringResource(R.string.api_key), secret = true, enabled = editable)
        }
        item(key = "test", contentType = "status") {
            Column(verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                BexButton({
                    draft.failure = null; draft.connected = null
                    runtime.inspectProfile(draft.profile, InspectionAction.CONNECTION, draft.token)
                }, Modifier.fillMaxWidth(), enabled = editable && draft.profile.apiKey.isNotBlank() && draft.profile.baseUrl.isNotBlank(), selected = true) {
                    BexText(stringResource(if (busy) R.string.testing_model_connection else R.string.test_connection))
                }
                val failure = draft.failure ?: snapshot.failure
                when {
                    failure != null -> BexFormHint(stringResource(failureText(failure)), color = BexTheme.colors.error)
                    draft.connected == true -> BexFormHint(
                        if (draft.models.isEmpty()) stringResource(R.string.connection_success)
                        else stringResource(R.string.connection_ready_models, draft.models.size), color = BexTheme.colors.text)
                    else -> BexFormHint(stringResource(R.string.connection_test_hint))
                }
            }
        }
        item(key = "advanced", contentType = "disclosure") {
            BexDisclosure(stringResource(R.string.advanced_settings), draft.advancedExpanded,
                { draft.advancedExpanded = !draft.advancedExpanded }, enabled = editable)
        }
        if (draft.advancedExpanded) advancedConnectionFields(draft, runtime, active, editable)
    }
}

@Composable
private fun ConnectionProviderField(draft: ModelDraft, runtime: ExecutionRuntime, active: Boolean, editable: Boolean) {
    val profile = draft.profile
    val customLabel = stringResource(R.string.custom_provider)
    val presets = runtime.presets
    val choices = remember(presets, customLabel) { presets.map {
        BexChoice(it.id, it.name, ModelLogos.resolve(it.id) ?: R.drawable.ic_model)
    } + BexChoice("custom", customLabel, R.drawable.ic_model) }
    val selected = if (draft.custom) "custom" else profile.providerId
    BexDropdown(choices.firstOrNull { it.id == selected }?.label ?: customLabel, selected, choices, { id ->
        val preset = presets.firstOrNull { it.id == id }
        val initial = if (preset == null) ModelProfile(id = profile.id, dialect = ReasoningDialect.OPENAI)
            else ModelProfile(id = profile.id, name = preset.name, providerId = preset.id, baseUrl = preset.baseUrl,
                dialect = preset.dialect, protocol = preset.protocol)
        draft.changeProvider(initial, preset == null, runtime.state.value.settings.cachedModels(initial))
    }, active = active, enabled = editable, title = stringResource(R.string.provider_presets))
}

/** 高级字段各自作为惰性列表项，收起时保留草稿，不构建整张长表单。 */
private fun LazyListScope.advancedConnectionFields(draft: ModelDraft, runtime: ExecutionRuntime, active: Boolean, editable: Boolean) {
    item(key = "protocol", contentType = "field") {
        val profile = draft.profile
        val labels = mapOf(
            ConversationProtocol.OPENAI_CHAT_COMPLETIONS to stringResource(R.string.protocol_chat_completions),
            ConversationProtocol.OPENAI_RESPONSES to stringResource(R.string.protocol_responses),
            ConversationProtocol.ANTHROPIC_MESSAGES to stringResource(R.string.protocol_anthropic_messages),
        )
        BexDropdown(labels.getValue(profile.protocol), profile.protocol.name,
            runtime.protocols.map { BexChoice(it.id.name, labels.getValue(it.id)) }, { value ->
                val protocol = ConversationProtocol.valueOf(value)
                draft.editConnection(profile.copy(protocol = protocol))
            }, active = active, enabled = editable, title = stringResource(R.string.conversation_protocol),
            helper = stringResource(R.string.conversation_protocol_help))
    }
    item(key = "endpoint", contentType = "field") {
        BexField(draft.profile.baseUrl, { draft.editConnection(draft.profile.copy(baseUrl = it)) },
            stringResource(R.string.base_url), enabled = editable,
            helper = if (draft.custom) stringResource(R.string.custom_connection_address_help) else null)
    }
    if (draft.profile.protocol == ConversationProtocol.ANTHROPIC_MESSAGES) item(key = "version", contentType = "field") {
        BexField(draft.profile.anthropicVersion, { draft.editConnection(draft.profile.copy(anthropicVersion = it)) },
            stringResource(R.string.anthropic_api_version), enabled = editable)
    }
    if (draft.profile.protocol == ConversationProtocol.OPENAI_CHAT_COMPLETIONS) item(key = "reasoning", contentType = "field") {
        val profile = draft.profile
        val labels = mapOf(ReasoningDialect.NONE to stringResource(R.string.reasoning_format_none),
            ReasoningDialect.OPENAI to "OpenAI", ReasoningDialect.DEEPSEEK to "DeepSeek",
            ReasoningDialect.QWEN to "Qwen", ReasoningDialect.OPENROUTER to "OpenRouter")
        BexDropdown(labels.getValue(profile.dialect), profile.dialect.name,
            ReasoningDialect.entries.map { BexChoice(it.name, labels.getValue(it)) },
            { draft.editConnection(profile.copy(dialect = ReasoningDialect.valueOf(it))) },
            active = active, enabled = editable, title = stringResource(R.string.reasoning_format))
    }
    item(key = "reasoning-on", contentType = "field") {
        BexField(draft.profile.reasoningOn, { draft.editConnection(draft.profile.copy(reasoningOn = it)) },
            stringResource(R.string.reasoning_parameters_on), enabled = editable, helper = stringResource(R.string.reasoning_parameters_help))
    }
    item(key = "reasoning-off", contentType = "field") {
        BexField(draft.profile.reasoningOff, { draft.editConnection(draft.profile.copy(reasoningOff = it)) },
            stringResource(R.string.reasoning_parameters_off), enabled = editable)
    }
    item(key = "test-model", contentType = "field") {
        BexField(draft.profile.model, draft::selectTestModel, stringResource(R.string.test_model_id), enabled = editable,
            helper = stringResource(R.string.test_model_help))
    }
    item(key = "logo", contentType = "field") {
        val profile = draft.profile
        val automatic = stringResource(R.string.model_logo_automatic)
        val generic = stringResource(R.string.model_logo_generic)
        val choices = remember(profile.providerId, profile.model, automatic, generic) {
            listOf(BexChoice("", automatic, ModelLogos.resolve(profile.providerId, profile.model) ?: R.drawable.ic_model),
                BexChoice("generic", generic, R.drawable.ic_model)) + ModelLogos.presets.map { BexChoice(it.key, it.name, it.image) }
        }
        BexDropdown(choices.firstOrNull { it.id == profile.logoKey }?.label ?: automatic, profile.logoKey,
            choices, draft::selectLogo, active = active, enabled = editable, title = stringResource(R.string.model_logo))
    }
}
