package com.agentlab.bex.layer02_ui.chat

import com.agentlab.bex.layer02_ui.components.BexMotion
import com.agentlab.bex.layer02_ui.components.BexStyle
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.imeAnimationTarget
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxWidth
import com.agentlab.bex.layer02_ui.components.BexAppLogo
import com.agentlab.bex.layer02_ui.components.BexTheme
import com.agentlab.bex.layer02_ui.components.BexText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.agentlab.bex.R

/** 每次进入空白对话时选一句欢迎语，重组或键盘变化时保持不变。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatWelcome(modifier: Modifier = Modifier) {
    val greetings = stringArrayResource(R.array.chat_welcome_messages)
    val greetingIndex = rememberSaveable { greetings.indices.random() }
    val density = LocalDensity.current
    val keyboardHeight = WindowInsets.imeAnimationTarget.getBottom(density)
    val navigationHeight = WindowInsets.navigationBars.getBottom(density)
    // 根据输入法动画的目标判断方向，在开始收起时立即回落，不等可见状态变为 false。
    val keyboardVisible = keyboardHeight > navigationHeight
    // 收起时目标 Insets 会立刻归零，保留展开高度让返回动画完整执行。
    val lastKeyboardHeight = remember { mutableIntStateOf(0) }
    SideEffect {
        if (keyboardHeight > navigationHeight) lastKeyboardHeight.intValue = keyboardHeight
    }
    val expandedKeyboardHeight = if (keyboardHeight > navigationHeight) {
        keyboardHeight
    } else {
        lastKeyboardHeight.intValue
    }
    val motion = BexMotion.welcome
    val transition = updateTransition(keyboardVisible, label = "欢迎语键盘过渡")
    val offset = transition.animateFloat(
        transitionSpec = {
            motion.spec(targetState)
        },
        label = "欢迎语位移进度",
    ) { visible -> if (visible) 1f else 0f }
    val opacity = transition.animateFloat(
        transitionSpec = {
            motion.spec(targetState)
        },
        label = "欢迎语透明度",
    ) { visible -> motion.alpha(visible) }
    BoxWithConstraints(
        modifier = modifier.padding(horizontal = BexStyle.xl),
        contentAlignment = Alignment.Center,
    ) {
        // 使用输入法的最终高度，避免逐帧追逐系统键盘动画；限制上移距离以兼容横屏。
        val keyboardOffset = ((expandedKeyboardHeight - navigationHeight).coerceAtLeast(0) / 2f)
            .coerceAtMost(with(density) { maxHeight.toPx() } * 0.32f)
        Column(Modifier.fillMaxWidth().graphicsLayer {
                translationY = -keyboardOffset * offset.value
                alpha = opacity.value
            }, horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(BexStyle.lg)) {
            BexAppLogo()
            BexText(text = greetings[greetingIndex % greetings.size], style = BexTheme.title,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
