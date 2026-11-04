package com.agentlab.bex.layer02_ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.focusGroup
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput

/** 同窗口的二级页面层。底层页面由调用者保留；退出完成才卸载上层。 */
@Composable
fun BexPageOverlay(
    visible: Boolean, onBack: () -> Unit, backEnabled: Boolean = true,
    onClosed: () -> Unit = {}, onOpened: () -> Unit = {}, keepComposed: Boolean = false, content: @Composable () -> Unit,
) {
    val motion = BexMotion.page
    val state = remember { MutableTransitionState(false) }
    state.targetState = visible
    val transition = rememberTransition(state, label = "page")
    val progress = transition.animateFloat(transitionSpec = { motion.spec(targetState) }, label = "page position") {
        if (it) 1f else 0f
    }
    val opacity = transition.animateFloat(transitionSpec = { motion.spec(targetState) }, label = "page opacity") { motion.alpha(it) }
    val closed by rememberUpdatedState(onClosed)
    val opened by rememberUpdatedState(onOpened)
    LaunchedEffect(state.isIdle, state.currentState, visible) {
        if (state.isIdle && !state.currentState && !visible) closed()
        if (state.isIdle && state.currentState && visible) opened()
    }
    BackHandler(enabled = backEnabled && (visible || state.currentState || !state.isIdle), onBack = onBack)
    val revealed = visible || state.currentState || !state.isIdle
    if (keepComposed || revealed) {
        BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
            val width = constraints.maxWidth.toFloat()
            Box(Modifier.fillMaxSize().graphicsLayer {
                translationX = width * (1f - progress.value)
                alpha = opacity.value
            }.focusProperties { onEnter = { if (!revealed) cancelFocusChange() } }.focusGroup()
                .then(if (!revealed) Modifier.clearAndSetSemantics {} else Modifier).pointerInput(Unit) {
                // 上层空白也参与命中，不把触摸交给底层页面。
                awaitPointerEventScope { while (true) awaitPointerEvent() }
            }) { content() }
        }
    }
}

/** Keep the covered page's composition and scroll state, but skip its drawing work. */
@Composable
fun BexRetainedPage(covered: Boolean, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.drawWithContent { if (!covered) drawContent() }
        .then(if (covered) Modifier.clearAndSetSemantics {} else Modifier)) { content() }
}
