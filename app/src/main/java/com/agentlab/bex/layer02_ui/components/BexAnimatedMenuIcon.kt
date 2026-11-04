package com.agentlab.bex.layer02_ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.agentlab.bex.R

enum class BexMenuIconKind { ADD, CHEVRON, FORWARD }

/** 图标保持在同一个节点，通过图层形变，不在目标状态变化时直接替换图片。 */
@Composable
fun BexAnimatedMenuIcon(kind: BexMenuIconKind, expanded: Boolean,
    modifier: Modifier = Modifier, tint: Color = BexTheme.colors.text) {
    val motion = BexMotion.control
    val progress = animateFloatAsState(if (expanded) 1f else 0f,
        animationSpec = motion.spec(expanded), label = "menu icon morph")
    val rotation = if (kind == BexMenuIconKind.ADD) BexMotion.addIconRotation else BexMotion.chevronRotation
    val visibleAlpha = motion.alpha(true)
    val hiddenAlpha = motion.alpha(false)
    Box(modifier.size(BexStyle.icon)) {
        if (kind == BexMenuIconKind.ADD) {
            // 横线保留，竖线旋转并淡出，连续过渡为减号。
            BexIcon(R.drawable.ic_minus, null, tint = tint)
            BexIcon(R.drawable.ic_add_vertical, null, Modifier.graphicsLayer {
                rotationZ = rotation * progress.value
                alpha = visibleAlpha + (hiddenAlpha - visibleAlpha) * progress.value
            }, tint = tint)
        } else {
            BexIcon(R.drawable.ic_chevron_down, null, Modifier.graphicsLayer {
                rotationZ = if (kind == BexMenuIconKind.FORWARD) -rotation / 2 * (1 - progress.value) else rotation * progress.value
            }, tint = tint)
        }
    }
}
