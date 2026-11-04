package com.agentlab.bex.layer02_ui.components

import androidx.compose.animation.core.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/** 只在绘制阶段读取动画进度；动画帧不触发页面重组。 */
@Composable
fun BexBusy(modifier: Modifier = Modifier) {
    val colors = BexTheme.colors
    val stroke = BexStyle.stroke
    val rotation = BexMotion.loading
    val transition = rememberInfiniteTransition(label = "busy")
    val angle = transition.animateFloat(0f, 360f, rotation, label = "rotation")
    Canvas(modifier.size(BexStyle.xl).semantics { progressBarRangeInfo = ProgressBarRangeInfo.Indeterminate }) {
        drawArc(colors.muted, angle.value, 250f, false, style = Stroke(stroke.toPx(), cap = StrokeCap.Round))
    }
}

/** 同窗口侧栏：列表保留组合，宽度先由约束得出，避免新建窗口和首帧测量回写。 */
@Composable
fun BexDrawer(open: Boolean, backEnabled: Boolean = true, onDismiss: () -> Unit, onClosed: () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    val title = stringResource(R.string.chat_title)
    val widthFraction = LocalResources.current.getFraction(R.fraction.bex_drawer_width, 1, 1)
    val motion = BexMotion.drawer
    val scrimAlpha = BexMotion.scrimAlpha
    val state = remember { MutableTransitionState(false) }
    state.targetState = open
    val transition = rememberTransition(state, label = "drawer")
    val progress = transition.animateFloat(transitionSpec = { motion.spec(targetState) }, label = "drawer position") { if (it) 1f else 0f }
    val opacity = transition.animateFloat(transitionSpec = { motion.spec(targetState) }, label = "drawer opacity") { motion.alpha(it) }
    val revealed = open || state.currentState || !state.isIdle
    val closed by rememberUpdatedState(onClosed)
    LaunchedEffect(state.isIdle, state.currentState, open) {
        if (state.isIdle && !state.currentState && !open) closed()
    }
    BackHandler(enabled = revealed && backEnabled, onBack = onDismiss)
    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val drawerWidth = minOf(maxWidth * widthFraction, BexStyle.drawerMax)
        val width = with(androidx.compose.ui.platform.LocalDensity.current) { drawerWidth.toPx() }
        if (revealed) {
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = progress.value }
                .background(Color.Black.copy(alpha = scrimAlpha))
                .clickable(interactionSource = null, indication = null, onClick = onDismiss))
        }
        BexPanel(
            Modifier.fillMaxHeight().width(drawerWidth)
                .graphicsLayer { translationX = -width * (1f - progress.value); alpha = opacity.value }
                .focusProperties { onEnter = { if (!revealed) cancelFocusChange() } }.focusGroup()
                .then(if (!revealed) Modifier.clearAndSetSemantics {} else Modifier.semantics { paneTitle = title })
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } },
            color = BexTheme.colors.background, shape = BexShapes.drawer,
        ) { Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)), content = content) }
    }
}

@Composable
fun BexConfirm(
    title: String, message: String, confirm: String, cancel: String,
    onConfirm: () -> Unit, onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss) {
        BexPanel(Modifier.fillMaxWidth(), color = BexTheme.colors.panel, shape = BexShapes.panel) {
            Column(Modifier.padding(BexStyle.xl), verticalArrangement = Arrangement.spacedBy(BexStyle.lg)) {
                BexText(title, style = BexTheme.heading)
                BexText(message)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    BexButton(onDismiss) { BexText(cancel) }
                    BexButton(onConfirm) { BexText(confirm, color = BexTheme.colors.error) }
                }
            }
        }
    }
}

@Composable
fun BexInfoDialog(title: String, message: String, close: String, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        BexPanel(Modifier.fillMaxWidth(), color = BexTheme.colors.panel, shape = BexShapes.panel) {
            Column(Modifier.padding(BexStyle.xl), verticalArrangement = Arrangement.spacedBy(BexStyle.lg)) {
                BexText(title, style = BexTheme.heading)
                BexText(message)
                BexButton(onDismiss, Modifier.align(Alignment.End)) { BexText(close) }
            }
        }
    }
}
