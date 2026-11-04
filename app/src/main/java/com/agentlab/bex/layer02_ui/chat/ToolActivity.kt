package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.*

/** 工具节点使用公共状态；已完成节点不启动计时器或无限动画。 */
@Composable
internal fun ToolActivity(statuses: List<ToolExecutionStatus>, live: Boolean, interactive: Boolean) {
    if (statuses.isEmpty()) return
    var expanded by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
        if (!live) BexToolButton({ expanded = !expanded }, stringResource(R.string.tool_activity), compact = true, enabled = interactive) {
            BexText(stringResource(R.string.tool_activity_count, statuses.size), style = BexTheme.caption)
            Spacer(Modifier.width(BexStyle.xs))
            BexAnimatedMenuIcon(BexMenuIconKind.CHEVRON, expanded)
        }
        if (live || expanded || statuses.any { it.phase in setOf(ToolExecutionPhase.FAILED, ToolExecutionPhase.TIMED_OUT, ToolExecutionPhase.CANCELLED) })
            statuses.forEach { status -> key(status.callId) { ToolActivityRow(status) } }
    }
}

@Composable
private fun ToolActivityRow(status: ToolExecutionStatus) {
    val name = when (status.display.kind) {
        ToolDisplayKind.WEB_SEARCH -> stringResource(R.string.web_search)
        ToolDisplayKind.WEB_READ -> stringResource(R.string.tool_web_read)
        ToolDisplayKind.ANDROID_SHELL -> stringResource(R.string.capability_commandline)
        ToolDisplayKind.CREATE_SKILL -> stringResource(R.string.capability_create_skill)
        ToolDisplayKind.DELETE_SKILL -> stringResource(R.string.capability_delete_skill)
        else -> status.display.name
    }
    val label = stringResource(when (status.phase) {
        ToolExecutionPhase.STARTING -> R.string.tool_starting
        ToolExecutionPhase.RELEASING -> R.string.tool_releasing
        ToolExecutionPhase.SUCCEEDED -> R.string.tool_succeeded
        ToolExecutionPhase.FAILED -> R.string.tool_failed
        ToolExecutionPhase.TIMED_OUT -> R.string.tool_timeout
        ToolExecutionPhase.CANCELLED -> R.string.tool_cancelled
        ToolExecutionPhase.CACHED -> R.string.tool_cached
        ToolExecutionPhase.RUNNING -> when (status.progress.step) {
            ToolProgressStep.VALIDATING -> R.string.tool_validating
            ToolProgressStep.CONNECTING -> R.string.tool_connecting
            ToolProgressStep.SEARCHING -> R.string.tool_searching
            ToolProgressStep.READING -> R.string.tool_reading
            ToolProgressStep.EXECUTING -> R.string.tool_executing
            ToolProgressStep.LOADING -> R.string.tool_loading
            ToolProgressStep.SAVING -> R.string.tool_saving
            ToolProgressStep.DELETING -> R.string.tool_deleting
            ToolProgressStep.FINISHING -> R.string.tool_releasing
        }
    })
    val category = stringResource(when (status.type) {
        CapabilityType.FUNCTION_CALL -> R.string.capability_function
        CapabilityType.MCP -> R.string.capability_mcp
        CapabilityType.SKILL -> R.string.capability_skill
    })
    val failed = status.phase in setOf(ToolExecutionPhase.FAILED, ToolExecutionPhase.TIMED_OUT)
    val color = if (failed) BexTheme.colors.error else BexTheme.colors.muted
    val fraction = status.progress.fraction.takeIf { status.active }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BexStyle.xs)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
            BexText(name, Modifier.weight(1f), style = BexTheme.caption)
            BexText(label, style = BexTheme.caption, color = color)
        }
        BexText(stringResource(R.string.tool_elapsed, category, status.elapsedMs / 1000), style = BexTheme.caption, color = color)
        if (status.active && fraction == null && status.progress.completed != null && status.progress.unit != ToolProgressUnit.UNITS)
            BexText(stringResource(if (status.progress.unit == ToolProgressUnit.BYTES) R.string.tool_bytes else R.string.tool_characters,
                status.progress.completed), style = BexTheme.caption, color = color)
        if (fraction != null) {
            BexPanel(Modifier.fillMaxWidth().height(BexStyle.xs), color = BexTheme.colors.selected) {
                BexPanel(Modifier.fillMaxWidth(fraction).fillMaxHeight(), color = BexTheme.colors.accent) {}
            }
            BexText(stringResource(R.string.tool_percent, (fraction * 100).toInt()), style = BexTheme.caption, color = color)
        }
    }
}

@Composable
internal fun ConversationActivity(phase: ConversationPhase) {
    val label = when (phase) {
        ConversationPhase.PREPARING -> R.string.conversation_preparing
        ConversationPhase.WAITING_MODEL -> R.string.conversation_waiting
        ConversationPhase.THINKING -> R.string.conversation_thinking
        ConversationPhase.RESPONDING -> R.string.conversation_responding
        ConversationPhase.USING_TOOL -> R.string.conversation_using_tool
        ConversationPhase.COMPLETED -> R.string.conversation_completed
        ConversationPhase.FAILED -> R.string.conversation_failed
        ConversationPhase.CANCELLED -> R.string.conversation_cancelled
    }
    BexText(stringResource(label), style = BexTheme.caption, color = BexTheme.colors.muted)
}
