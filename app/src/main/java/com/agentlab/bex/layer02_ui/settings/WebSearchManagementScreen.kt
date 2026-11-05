package com.agentlab.bex.layer02_ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.agentlab.bex.R
import com.agentlab.bex.layer01_execution.ExecutionRuntime
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer02_ui.failureText
import com.agentlab.bex.layer06_common.model.*
import java.util.UUID
import kotlinx.coroutines.launch

/** 搜索服务目录与编辑器分离；草稿变化立即使本次测试失效。 */
@Composable
internal fun WebSearchSettingsPage(snapshot: ChatSnapshot, runtime: ExecutionRuntime,
    scroll: LazyListState, active: Boolean, editorSession: String, onBack: () -> Unit) {
    var editing by remember(editorSession) { mutableStateOf(false) }
    var settled by remember(editorSession) { mutableStateOf(false) }
    var prepared by remember(editorSession) { mutableStateOf(false) }
    var exists by remember(editorSession) { mutableStateOf(false) }
    var draft by remember(editorSession) { mutableStateOf(WebSearchSource()) }
    var token by remember(editorSession) { mutableStateOf(UUID.randomUUID().toString()) }
    var advanced by remember(editorSession) { mutableStateOf(false) }
    var custom by remember(editorSession) { mutableStateOf(false) }
    var timeout by remember(editorSession) { mutableStateOf("60000") }
    var deleting by remember(editorSession) { mutableStateOf(false) }
    val editorScroll = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    var opening by remember(editorSession) { mutableStateOf(false) }
    val close = { runtime.cancelWebInspection(); focus.clearFocus(); keyboard?.hide(); editing = false; settled = false }
    val open: (WebSearchSource?) -> Unit = { source ->
        if (!opening && !editing) {
            opening = true
            runtime.cancelWebInspection()
            draft = source ?: WebSearchSource()
            exists = source != null
            token = UUID.randomUUID().toString()
            custom = draft.baseUrl != "https://api.deepseek.com"
            advanced = custom
            timeout = draft.timeoutMs.toString()
            prepared = true
            scope.launch {
                try { editorScroll.scrollToItem(0); editing = true } finally { opening = false }
            }
        }
    }
    val change: (WebSearchSource) -> Unit = { value ->
        runtime.cancelWebInspection(); token = UUID.randomUUID().toString(); draft = value.copy(tested = false)
    }
    LaunchedEffect(active) { if (!active) runtime.cancelWebInspection() }
    BackHandler(enabled = active && editing, onBack = close)
    Box(Modifier.fillMaxSize()) {
        BexRetainedPage(editing && settled, Modifier.fillMaxSize()) {
            SettingsListFrame(stringResource(R.string.search_model_management), onBack, scroll,
                active = active && !editing, footer = {
                    BexButton({ open(null) }, Modifier.fillMaxWidth().padding(BexStyle.lg),
                        enabled = active && !editing && !snapshot.savingSettings, filled = true) {
                        BexText(stringResource(R.string.add_search_model), color = BexTheme.colors.onAccent)
                    }
                }) {
                val web = snapshot.settings.webSearch
                if (web.sources.isEmpty()) item(key = "empty", contentType = "hint") { BexFormHint(stringResource(R.string.no_search_models)) }
                val tested = web.sources.filter { it.tested }
                if (tested.isNotEmpty()) item(key = "selection", contentType = "field") {
                    BexDropdown(web.selected?.takeIf { it.tested }?.name.orEmpty(), web.selectedId.orEmpty(),
                        tested.map { BexChoice(it.id, it.name) }, runtime::selectWebSource,
                        active = active && !editing, enabled = !snapshot.savingSettings, title = stringResource(R.string.selected_search_model))
                }
                items(web.sources, key = { it.id }, contentType = { "source" }) { source ->
                    BexMenuItem(source.name, { open(source) }, subtitle = source.baseUrl,
                        enabled = active && !editing && !snapshot.savingSettings,
                        leading = { BexModelLogo(if (source.baseUrl == "https://api.deepseek.com") "deepseek" else "custom") })
                }
                item(key = "help", contentType = "hint") { BexFormHint(stringResource(R.string.search_model_help)) }
                snapshot.failure?.let { failure -> item(key = "failure", contentType = "status") {
                    BexFormHint(stringResource(failureText(failure)), color = BexTheme.colors.error)
                } }
            }
        }
        BexPageOverlay(visible = editing, onBack = close, backEnabled = active, keepComposed = prepared,
            onOpened = { settled = true }, onClosed = { settled = false }) {
            val result = snapshot.webInspection.takeIf { it.token == token }
            val editable = active && editing && !snapshot.savingSettings && result?.busy != true
            val saved = snapshot.settings.webSearch.sources.firstOrNull { it.id == draft.id }
            val unchanged = saved?.tested == true && saved.copy(name = draft.name) == draft.copy(tested = true)
            val valid = draft.name.isNotBlank() && draft.name.length <= 128 && draft.apiKey.isNotBlank() && draft.timeoutMs in 100..60_000
            SettingsListFrame(stringResource(if (exists) R.string.edit_search_model else R.string.add_search_model), close,
                editorScroll, active = active && editing, footer = {
                    Row(Modifier.fillMaxWidth().padding(BexStyle.lg), horizontalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                        BexButton({ runtime.saveWebSource(draft) { close() } }, Modifier.weight(1f),
                            enabled = editable && valid && (unchanged || result?.success == true), filled = true) {
                            BexText(stringResource(R.string.save), color = BexTheme.colors.onAccent)
                        }
                        if (exists) BexButton({ deleting = true }, Modifier.weight(1f), enabled = editable) {
                            BexText(stringResource(R.string.delete), color = BexTheme.colors.error)
                        }
                    }
                }) {
                item(key = "name", contentType = "field") {
                    BexField(draft.name, { draft = draft.copy(name = it) }, stringResource(R.string.profile_name), enabled = editable)
                }
                item(key = "provider", contentType = "field") {
                    val choices = listOf(BexChoice("deepseek", "DeepSeek"), BexChoice("custom", stringResource(R.string.custom_deepseek)))
                    BexDropdown(choices[if (custom) 1 else 0].label, if (custom) "custom" else "deepseek", choices, {
                        custom = it == "custom"; advanced = custom
                        change(draft.copy(baseUrl = if (custom) "" else "https://api.deepseek.com"))
                    }, active = active && editing, enabled = editable, title = stringResource(R.string.provider_presets))
                }
                item(key = "key", contentType = "field") {
                    BexField(draft.apiKey, { change(draft.copy(apiKey = it)) }, stringResource(R.string.api_key), secret = true, enabled = editable)
                }
                item(key = "test", contentType = "test") {
                    BexButton({ runtime.inspectWebSource(draft.copy(baseUrl = draft.baseUrl.trim().trimEnd('/'), apiKey = draft.apiKey.trim()), token) },
                        Modifier.fillMaxWidth(), enabled = editable && valid) { BexText(stringResource(R.string.test_search)) }
                    if (result?.busy == true) BexFormHint(stringResource(R.string.search_testing))
                    else if (result?.success == true || unchanged) BexFormHint(stringResource(R.string.search_test_success))
                    else result?.failure?.let { BexFormHint(stringResource(failureText(it)), color = BexTheme.colors.error) }
                }
                item(key = "advanced", contentType = "disclosure") {
                    BexDisclosure(stringResource(R.string.advanced_settings), advanced, { advanced = !advanced }, enabled = editable)
                }
                if (advanced) {
                    item(key = "address", contentType = "field") {
                        BexField(draft.baseUrl, { change(draft.copy(baseUrl = it)) }, stringResource(R.string.search_base_url), enabled = editable,
                            helper = stringResource(R.string.search_address_help))
                    }
                    item(key = "timeout", contentType = "field") {
                        BexField(timeout, { timeout = it; change(draft.copy(timeoutMs = it.toLongOrNull() ?: 0)) },
                            stringResource(R.string.capability_timeout), keyboardType = KeyboardType.Number, enabled = editable,
                            helper = stringResource(R.string.search_timeout_help))
                    }
                }
            }
        }
    }
    if (deleting) BexConfirm(stringResource(R.string.delete_profile_title), stringResource(R.string.delete_profile_body),
        stringResource(R.string.delete), stringResource(R.string.cancel), onConfirm = {
            runtime.deleteWebSource(draft.id) { deleting = false; close() }
        }, onDismiss = { deleting = false })
}
