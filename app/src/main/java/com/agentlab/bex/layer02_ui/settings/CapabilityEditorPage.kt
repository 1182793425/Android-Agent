package com.agentlab.bex.layer02_ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import com.agentlab.bex.R
import com.agentlab.bex.layer01_execution.ExecutionRuntime
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer02_ui.failureText
import com.agentlab.bex.layer06_common.model.*

/** 用户仅编辑 MCP 服务与文本技能；函数调用由开发者实现，不能通过此表单创建。 */
@Composable
internal fun CapabilityEditorPage(draft: CapabilityConfig, snapshot: ChatSnapshot, runtime: ExecutionRuntime,
    scroll: LazyListState, active: Boolean, exists: Boolean, token: String, editorSession: String, typeName: String,
    onChange: (CapabilityConfig) -> Unit, onBack: () -> Unit, onDelete: () -> Unit) {
    if (draft.type == CapabilityType.FUNCTION_CALL) return
    val inspection = snapshot.capabilityInspection
    val busy = inspection.token == token && inspection.busy
    val editable = active && !snapshot.savingSettings && !busy
    var timeoutText by remember(editorSession) { mutableStateOf(draft.timeoutMs.toString()) }
    SettingsListFrame(typeName, onBack, scroll, active = active, footer = {
        Row(Modifier.fillMaxWidth().padding(BexStyle.lg), horizontalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
            BexButton({ runtime.saveCapability(draft, existing = exists) { onBack() } }, Modifier.weight(1f),
                enabled = editable && draft.name.isNotBlank(), filled = true) {
                BexText(stringResource(R.string.save), color = BexTheme.colors.onAccent)
            }
            if (exists) BexButton(onDelete, Modifier.weight(1f), enabled = editable) {
                BexText(stringResource(R.string.delete), color = BexTheme.colors.error)
            }
        }
    }) {
        item { BexField(draft.name, { onChange(draft.copy(name = it)) }, stringResource(R.string.capability_name), enabled = editable) }
        item { BexToggleRow(stringResource(R.string.capability_enabled), draft.enabled, { onChange(draft.copy(enabled = it)) }, enabled = editable, inPanel = false) }
        item { BexField(draft.description, { onChange(draft.copy(description = it)) }, stringResource(R.string.capability_description),
            singleLine = false, enabled = editable) }
        item { BexField(timeoutText, { timeoutText = it; onChange(draft.copy(timeoutMs = it.toLongOrNull() ?: 0)) },
            stringResource(R.string.capability_timeout), keyboardType = KeyboardType.Number, enabled = editable) }
        if (draft.type != CapabilityType.MCP) item {
            BexField(draft.operation, { onChange(draft.copy(operation = it)) }, stringResource(R.string.capability_operation), enabled = editable,
                helper = stringResource(R.string.capability_operation_help))
        }
        if (draft.type == CapabilityType.SKILL) {
            item { BexField(draft.skillContent, { onChange(draft.copy(skillContent = it)) }, stringResource(R.string.capability_skill_content),
                singleLine = false, enabled = editable, helper = stringResource(R.string.capability_skill_help)) }
        } else {
            item { BexField(draft.endpoint, { onChange(draft.copy(endpoint = it)) }, stringResource(R.string.capability_endpoint),
                keyboardType = KeyboardType.Uri, enabled = editable,
                helper = stringResource(R.string.capability_mcp_help)) }
            item { BexField(draft.headers, { onChange(draft.copy(headers = it)) }, stringResource(R.string.capability_headers),
                secret = true, enabled = editable) }
            item {
                Column(verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                    BexButton({ runtime.inspectCapability(draft, token) }, Modifier.fillMaxWidth(),
                        enabled = editable && draft.endpoint.isNotBlank() && draft.name.isNotBlank()) {
                        BexText(stringResource(R.string.capability_sync_mcp))
                    }
                    if (active && busy) BexBusy()
                    if (inspection.token == token) {
                        inspection.failure?.let { BexFormHint(stringResource(failureText(it)), color = BexTheme.colors.error) }
                        if (inspection.success) BexFormHint(stringResource(R.string.capability_sync_success))
                    }
                    BexFormHint(stringResource(R.string.capability_tool_count, draft.operations.size))
                }
            }
            items(draft.operations, key = { it.name }) { operation ->
                Column(Modifier.fillMaxWidth().padding(horizontal = BexStyle.formInset), verticalArrangement = Arrangement.spacedBy(BexStyle.xs)) {
                    BexText(operation.name)
                    BexText(operation.description, style = BexTheme.caption, color = BexTheme.colors.muted)
                }
            }
        }
        snapshot.failure?.let { failure ->
            item(key = "failure", contentType = "status") { BexFormHint(stringResource(failureText(failure)), color = BexTheme.colors.error) }
        }
    }
}

/** 网页服务独立配置；当前只有 DeepSeek 适配，保留厂商选择入口便于后续扩展。 */
@Composable
internal fun WebSearchSettingsPage(draft: WebSearchConfig, snapshot: ChatSnapshot, runtime: ExecutionRuntime,
    scroll: LazyListState, active: Boolean, editorSession: String, onChange: (WebSearchConfig) -> Unit, onBack: () -> Unit) {
    var timeoutText by remember(editorSession) { mutableStateOf(draft.timeoutMs.toString()) }
    val editable = active && !snapshot.savingSettings
    SettingsListFrame(stringResource(R.string.capability_web_settings), onBack, scroll, active = active, footer = {
        BexButton({ runtime.saveWebSearch(draft, runtime.state.value.settings.webSearchAndReadEnabled) { onBack() } },
            Modifier.fillMaxWidth().padding(BexStyle.lg), enabled = editable && draft.timeoutMs in 100..300_000L &&
                (!snapshot.settings.webSearchAndReadEnabled || draft.apiKey.isNotBlank()), filled = true) {
            BexText(stringResource(R.string.save), color = BexTheme.colors.onAccent)
        }
    }) {
        item { BexDropdown("DeepSeek", draft.providerId, listOf(BexChoice("deepseek", "DeepSeek")),
            { onChange(draft.copy(providerId = it)) }, active = active, enabled = editable, title = stringResource(R.string.provider_presets)) }
        item { BexField(draft.apiKey, { onChange(draft.copy(apiKey = it)) }, stringResource(R.string.api_key), secret = true, enabled = editable,
            helper = stringResource(R.string.capability_web_help)) }
        item { BexField(timeoutText, { timeoutText = it; onChange(draft.copy(timeoutMs = it.toLongOrNull() ?: 0)) },
            stringResource(R.string.capability_timeout), keyboardType = KeyboardType.Number, enabled = editable) }
        snapshot.failure?.let { failure ->
            item(key = "failure", contentType = "status") { BexFormHint(stringResource(failureText(failure)), color = BexTheme.colors.error) }
        }
    }
}
