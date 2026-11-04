package com.agentlab.bex.layer02_ui.components

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.RectangleShape

/** 统一圆角；圆形/胶囊与贴边直角属于几何形状，不单独设局部半径。 */
object BexShapes {
    val rectangle = RectangleShape
    val circle = CircleShape
    val panel @Composable get() = RoundedCornerShape(BexStyle.radius)
    // 同心嵌套圆角：不能直接把外框半径复用于内缩后的选中背景。
    val active @Composable get() = RoundedCornerShape(
        (BexStyle.radius - BexStyle.activeInset).coerceAtLeast(BexStyle.none),
    )
    val drawer @Composable get() = RoundedCornerShape(
        topStart = BexStyle.none, bottomStart = BexStyle.none,
        topEnd = BexStyle.radius, bottomEnd = BexStyle.radius,
    )
}
