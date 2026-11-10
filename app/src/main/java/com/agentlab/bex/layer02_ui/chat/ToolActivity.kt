package com.agentlab.bex.layer02_ui.chat

import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.*

/** 过程入口直接绘制在页面背景；动画只在绘制阶段读取进度，不驱动整条时间线重组。 */
@Composable
internal fun ProcessHeader(label: String, running: Boolean, expanded: Boolean, interactive: Boolean,
    onClick: () -> Unit, arrow: Boolean = true, loading: Boolean = false) {
    val motion = BexMotion.control
    val interactions = remember { MutableInteractionSource() }
    val stateLabel = stringResource(if (expanded) R.string.control_expanded else R.string.control_collapsed)
    // 过程文字行按内容和箭头高度排版，不叠加工具栏按钮的最小触控高度。
    Row(Modifier.fillMaxWidth()
        .semantics { if (arrow) stateDescription = stateLabel }
        .then(if (arrow) Modifier.clickable(interactions, indication = null, enabled = interactive,
            role = Role.Button, onClick = onClick) else Modifier), verticalAlignment = Alignment.CenterVertically) {
        AnimatedContent(label, transitionSpec = {
            (fadeIn(motion.spec(true)) + slideInVertically(motion.spec(true)) { it / 3 }) togetherWith
                (fadeOut(motion.spec(false)) + slideOutVertically(motion.spec(false)) { -it / 3 })
        }, label = "process label") { text -> ProcessText(text, running && interactive) }
        if (arrow) {
            Spacer(Modifier.width(BexStyle.xs))
            if (loading) LoadingGlyph() else BexAnimatedMenuIcon(BexMenuIconKind.FORWARD, expanded, tint = BexTheme.colors.muted)
        }
    }
}

@Composable
private fun ProcessText(text: String, running: Boolean) {
    val base = BexTheme.colors.muted
    val highlight = BexTheme.colors.text
    val modifier = if (running) {
        val phase = rememberInfiniteTransition(label = "process shimmer").animateFloat(-1f, 2f,
            animationSpec = BexMotion.loading, label = "process shimmer position")
        Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
            drawContent()
            val start = (phase.value - 0.5f) * size.width
            drawRect(Brush.linearGradient(listOf(Color.Transparent, highlight, Color.Transparent),
                start = Offset(start, 0f), end = Offset(start + size.width, 0f)), blendMode = BlendMode.SrcAtop)
        }
    } else Modifier
    BexText(text, modifier, style = BexTheme.caption, color = base)
}

@Composable
internal fun ToolProcessHeader(status: ToolExecutionStatus?, expanded: Boolean, interactive: Boolean, live: Boolean,
    onClick: () -> Unit, loading: Boolean = false) {
    val name = if (status == null) stringResource(R.string.process_tool) else when (status.display.kind) {
        ToolDisplayKind.CONTEXT_READ -> stringResource(R.string.context_read_history)
        ToolDisplayKind.SCREEN -> screenToolLabel(status.operation)
        ToolDisplayKind.IMAGE_INSPECTION -> stringResource(R.string.screen_image_inspect)
        ToolDisplayKind.WEB_SEARCH -> stringResource(R.string.web_search)
        ToolDisplayKind.WEB_READ -> stringResource(R.string.tool_web_read)
        ToolDisplayKind.SEARCH_APPS -> stringResource(R.string.capability_search_apps)
        ToolDisplayKind.OPEN_APP -> stringResource(R.string.capability_open_app)
        ToolDisplayKind.ALARM -> stringResource(R.string.capability_alarm)
        ToolDisplayKind.CALENDAR -> stringResource(R.string.capability_calendar)
        ToolDisplayKind.ANDROID_SHELL -> stringResource(R.string.capability_commandline)
        ToolDisplayKind.CREATE_SKILL -> stringResource(R.string.capability_create_skill)
        ToolDisplayKind.DELETE_SKILL -> stringResource(R.string.capability_delete_skill)
        else -> status.display.name.ifBlank { status.operation }
    }
    val outcome = if (status == null && !live) stringResource(R.string.process_unknown) else stringResource(when (status?.phase) {
        ToolExecutionPhase.SUCCEEDED -> R.string.tool_succeeded
        ToolExecutionPhase.FAILED -> R.string.tool_failed
        ToolExecutionPhase.TIMED_OUT -> R.string.tool_timeout
        ToolExecutionPhase.CANCELLED -> R.string.tool_cancelled
        ToolExecutionPhase.CACHED -> R.string.tool_cached
        else -> R.string.process_running
    })
    val result = if (status?.phase == ToolExecutionPhase.SUCCEEDED || status?.phase == ToolExecutionPhase.CACHED)
        stringResource(R.string.tool_header_timed, outcome, (status.elapsedMs / 1000).toInt()) else outcome
    val occurrence = if((status?.invocation ?: 1) > 1) stringResource(R.string.tool_invocation, status!!.invocation) else ""
    ProcessHeader(stringResource(R.string.process_tool_label, name, result) + occurrence, live && status?.active != false,
        expanded, interactive, onClick, loading = loading)
}

/** 展开时展示真实耗时与工作量；没有总量时不绘制或模拟百分比。 */
@Composable
internal fun ToolProcessMetrics(status: ToolExecutionStatus) {
    // 结果和总耗时已显示在标题；详情只保留执行阶段与真实工作量。
    if (status.active) BexText(stringResource(when (status.phase) {
        ToolExecutionPhase.STARTING -> R.string.tool_starting
        ToolExecutionPhase.RELEASING -> R.string.tool_releasing
        else -> when (status.progress.step) {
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
    }), style = BexTheme.caption, color = BexTheme.colors.muted)
    if(!status.active && status.errorCode != null) BexText(stringResource(when(status.errorCode) { "PERMISSION_DENIED" -> R.string.tool_error_permission; "NETWORK_TIMEOUT", "TOOL_TIMEOUT" -> R.string.tool_error_timeout; "NETWORK_UNAVAILABLE" -> R.string.tool_error_network; "OPERATION_UNCERTAIN" -> R.string.tool_error_uncertain; "USER_DECLINED" -> R.string.tool_error_declined; else -> R.string.tool_error_details }), style = BexTheme.caption, color = BexTheme.colors.error)
    val fraction = status.progress.fraction.takeIf { status.active }
    if (fraction != null) BexText(stringResource(R.string.tool_percent, (fraction * 100).toInt()), style = BexTheme.caption)
    else if (status.active && status.progress.completed != null && status.progress.unit != ToolProgressUnit.UNITS)
        BexText(stringResource(if (status.progress.unit == ToolProgressUnit.BYTES) R.string.tool_bytes else R.string.tool_characters,
            status.progress.completed), style = BexTheme.caption, color = BexTheme.colors.muted)
}

@Composable
private fun LoadingGlyph() {
    val spin = rememberInfiniteTransition(label = "tool detail loading")
        .animateFloat(0f, 360f, animationSpec = BexMotion.loading, label = "tool detail rotation")
    val tint = BexTheme.colors.muted
    val stroke = BexStyle.stroke
    androidx.compose.foundation.Canvas(Modifier.size(BexStyle.icon)) {
        drawArc(tint, spin.value, 250f, false,
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = stroke.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
    }
}
