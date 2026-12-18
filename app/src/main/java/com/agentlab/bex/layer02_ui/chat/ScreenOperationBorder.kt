package com.agentlab.bex.layer02_ui.chat

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.ScreenResultNotice
import com.agentlab.bex.layer06_common.model.ScreenTaskState

/**
 * 接管期间的屏幕浮层：贴边的一圈呼吸光晕，不画实体边框。
 * 四层渐次变淡的描边叠出衰减感，路径在 drawWithCache 里缓存。
 */
@Composable
internal fun ScreenTakeoverOverlay(task: ScreenTaskState?, corners: List<Float>?, visible: Boolean = true) {
    if (!visible) return
    Box(Modifier.fillMaxSize()) {
        ScreenTakeoverBorder(corners)
        ScreenTaskCapsule(
            task,
            Modifier.align(Alignment.TopCenter)
                .widthIn(max = BexStyle.messageMax)
                .padding(top = statusBarInset() + BexStyle.sm)
                .padding(horizontal = BexStyle.lg),
        )
    }
}

@Composable
private fun ScreenTakeoverBorder(corners: List<Float>?) {
    val phase = rememberInfiniteTransition(label = "screen border").animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = BexMotion.loading, label = "screen border breath",
    )
    // 三角波加平滑插值：端点导数为零，循环处不会出现跳变，读起来像缓慢呼吸。
    val wave = 1f - kotlin.math.abs(2f * phase.value - 1f)
    val breath = (wave * wave * (3f - 2f * wave)).coerceIn(0f, 1f)
    val accent = BexTheme.colors.accent
    val brand = BexTheme.colors.brand
    // 只贴边发光，不画实体边框：同一路径上叠四层由窄到宽的半透明描边，
    // 越靠边越亮、越往里越淡，视觉上就是一圈光晕。
    val rim = BexStyle.md
    val near = BexStyle.lg
    val far = BexStyle.xl
    val haze = BexStyle.xl * 2
    val fallbackRadius = BexStyle.radius
    Box(Modifier.fillMaxSize().drawWithCache {
        // 路径放在屏幕边缘：描边一半落在屏外被自然裁掉，光晕从边缘往内衰减。
        fun corner(index: Int): CornerRadius {
            val radius = (corners?.getOrNull(index) ?: fallbackRadius.toPx())
                .coerceIn(0f, size.minDimension / 2)
            return CornerRadius(radius)
        }
        val outline = Path().apply {
            addRoundRect(RoundRect(0f, 0f, size.width, size.height,
                corner(0), corner(1), corner(2), corner(3)))
        }
        val rimStroke = Stroke(rim.toPx())
        val nearStroke = Stroke(near.toPx())
        val farStroke = Stroke(far.toPx())
        val hazeStroke = Stroke(haze.toPx())
        onDrawBehind {
            val color = lerp(accent, brand, breath)
            val glow = 0.78f + 0.32f * breath
            drawPath(outline, color.copy(alpha = 0.04f * glow), style = hazeStroke)
            drawPath(outline, color.copy(alpha = 0.07f * glow), style = farStroke)
            drawPath(outline, color.copy(alpha = 0.11f * glow), style = nearStroke)
            drawPath(outline, color.copy(alpha = 0.16f * glow), style = rimStroke)
        }
    })
}

/** 顶部小胶囊：只说正在做什么，不展示参数，也不压住状态栏与页面标题。 */
@Composable
private fun ScreenTaskCapsule(task: ScreenTaskState?, modifier: Modifier = Modifier) {
    if (task == null) return
    BexPanel(modifier, color = BexTheme.colors.panel, shape = BexShapes.panel,
        border = BorderStroke(BexStyle.border, BexTheme.colors.border)) {
        Row(Modifier.padding(horizontal = BexStyle.md, vertical = BexStyle.sm),
            horizontalArrangement = Arrangement.spacedBy(BexStyle.sm), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(BexStyle.xs).clip(BexShapes.circle).background(BexTheme.colors.accent))
            BexText(stringResource(screenStepLabel(task.step)), Modifier.weight(1f, fill = false),
                style = BexTheme.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun statusBarInset() = with(LocalDensity.current) {
    val context = LocalContext.current
    val pixels = remember(context) {
        val id = context.resources.getIdentifier("status_bar_height", "dimen", "android")
        if (id > 0) context.resources.getDimensionPixelSize(id) else 0
    }
    pixels.toDp()
}

internal fun screenStepLabel(step: String): Int = when (step) {
    "open_app" -> R.string.screen_step_open_app
    "observe_screen" -> R.string.screen_step_observe
    "capture_screen" -> R.string.screen_step_capture
    "click", "tap" -> R.string.screen_step_click
    "long_click" -> R.string.screen_step_long_click
    "set_text" -> R.string.screen_step_text
    "scroll" -> R.string.screen_step_scroll
    "swipe" -> R.string.screen_step_swipe
    "back" -> R.string.screen_step_back
    "wait" -> R.string.screen_step_wait
    "finish" -> R.string.screen_step_finish
    else -> R.string.screen_step_default
}

/** 任务收尾结果：只有结论与两个出口，参数与过程留在对话详情里。 */
@Composable
internal fun ScreenResultCard(notice: ScreenResultNotice, onReturnToApp: () -> Unit, onDismiss: () -> Unit,
    modifier: Modifier = Modifier) {
    BexPanel(modifier, color = BexTheme.colors.panel, shape = BexShapes.panel) {
        Column(Modifier.padding(BexStyle.lg), verticalArrangement = Arrangement.spacedBy(BexStyle.md)) {
            BexText(stringResource(if (notice.succeeded) R.string.screen_result_done else R.string.screen_result_pending),
                style = BexTheme.heading)
            BexText(notice.summary, Modifier.fillMaxWidth().heightIn(max = BexStyle.menuMax),
                style = BexTheme.body, maxLines = 8, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(BexStyle.sm)) {
                BexButton(onDismiss, Modifier.weight(1f)) { BexText(stringResource(R.string.screen_result_dismiss)) }
                BexButton(onReturnToApp, Modifier.weight(1f), filled = true) {
                    BexText(stringResource(R.string.screen_result_return))
                }
            }
        }
    }
}
