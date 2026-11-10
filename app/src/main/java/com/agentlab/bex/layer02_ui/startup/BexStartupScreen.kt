package com.agentlab.bex.layer02_ui.startup

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer02_ui.failureText
import com.agentlab.bex.layer06_common.model.ChatFailure

/** 启动 Logo 覆盖真实加载过程；仅播放一次轻微缩放，加载完成后淡出，不添加等待计时。 */
@Composable
internal fun BexStartupScreen(ready: Boolean, failure: ChatFailure?, onRetry: () -> Unit, onFinished: () -> Unit) {
    val motion = BexMotion.page
    val visibility = remember { MutableTransitionState(true) }
    visibility.targetState = !ready
    val transition = rememberTransition(visibility, label = "启动页")
    val opacity = transition.animateFloat(transitionSpec = { motion.spec(targetState) }, label = "启动页透明度") {
        if (it) 1f else 0f
    }
    val startScale = BexMotion.logoStartScale
    val scale = remember { Animatable(startScale) }
    LaunchedEffect(Unit) { scale.animateTo(1f, motion.spec(true)) }
    LaunchedEffect(visibility.isIdle, visibility.currentState, ready) {
        if (ready && visibility.isIdle && !visibility.currentState) onFinished()
    }
    BexPanel(Modifier.fillMaxSize().graphicsLayer { alpha = opacity.value }.pointerInput(Unit) {
        // 退场动画尚未结束时，启动页继续承接命中，避免触摸穿透到输入区。
        awaitPointerEventScope { while (true) awaitPointerEvent() }
    }) {
        BexAppLogo(Modifier.align(Alignment.Center).graphicsLayer { scaleX = scale.value; scaleY = scale.value })
        if (!ready && failure != null) Column(
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(BexStyle.xl),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
            BexText(stringResource(failureText(failure)), color = BexTheme.colors.error)
            BexButton(onRetry) { BexText(stringResource(R.string.retry)) }
        }
    }
}
