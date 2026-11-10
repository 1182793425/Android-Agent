package com.agentlab.bex.layer02_ui.chat

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.agentlab.bex.layer02_ui.components.*

/** 缓存周边路径和画笔，只在绘制阶段读取动画；四角半径来自当前屏幕窗口。 */
@Composable
internal fun ScreenOperationBorder(corners: List<Float>?) {
    val phase = rememberInfiniteTransition(label = "screen border").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = BexMotion.loading, label = "screen border position",
    )
    val color = BexTheme.colors.accent
    val highlight = BexTheme.colors.onAccent
    val width = BexStyle.xs * 2
    val glowWidth = BexStyle.lg
    val fallbackRadius = BexStyle.radius
    Box(Modifier.fillMaxSize().drawWithCache {
        val stroke = width.toPx()
        val inset = stroke / 2
        fun corner(index: Int): CornerRadius {
            val radius = ((corners?.getOrNull(index) ?: fallbackRadius.toPx()) - inset)
                .coerceIn(0f, (size.minDimension / 2 - inset).coerceAtLeast(0f))
            return CornerRadius(radius)
        }
        val outline = Path().apply {
            addRoundRect(RoundRect(inset, inset, size.width - inset, size.height - inset,
                corner(0), corner(1), corner(2), corner(3)))
        }
        val measure = PathMeasure().apply { setPath(outline, true) }
        val segment = Path()
        val base = Stroke(stroke)
        val glow = Stroke(stroke + glowWidth.toPx(), cap = StrokeCap.Round)
        val halo = Stroke(stroke * 2, cap = StrokeCap.Round)
        val core = Stroke(stroke, cap = StrokeCap.Round)
        val shine = Stroke(stroke / 3, cap = StrokeCap.Round)
        onDrawBehind {
            val length = measure.length
            if (length <= 0f) return@onDrawBehind
            val start = phase.value * length
            val end = start + length * 0.2f
            segment.reset()
            measure.getSegment(start, end.coerceAtMost(length), segment, true)
            if (end > length) measure.getSegment(0f, end - length, segment, true)
            drawPath(outline, color.copy(alpha = 0.2f), style = base)
            drawPath(segment, color.copy(alpha = 0.08f), style = glow)
            drawPath(segment, color.copy(alpha = 0.22f), style = halo)
            drawPath(segment, color, style = core)
            drawPath(segment, highlight.copy(alpha = 0.8f), style = shine)
        }
    })
}
