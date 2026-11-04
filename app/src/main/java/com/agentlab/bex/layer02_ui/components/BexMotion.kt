package com.agentlab.bex.layer02_ui.components

import androidx.compose.animation.core.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.integerResource
import com.agentlab.bex.R

/** 时间和无量纲曲线均来自 dimens.xml，业务代码只选择场景和进入/退出方向。 */
@Immutable
data class BexMotionPair(
    val enterMillis: Int, val exitMillis: Int, val enterCurve: Easing, val exitCurve: Easing,
    val enterAlpha: Float, val exitAlpha: Float,
) {
    init {
        require(enterMillis >= 0 && exitMillis >= 0)
        require(enterAlpha in 0f..1f && exitAlpha in 0f..1f)
    }
    fun alpha(entering: Boolean): Float = if (entering) enterAlpha else exitAlpha
    fun <T> spec(entering: Boolean): TweenSpec<T> = tween(
        durationMillis = if (entering) enterMillis else exitMillis,
        easing = if (entering) enterCurve else exitCurve,
    )
}
object BexMotion {
    val page @Composable get() = pair(R.integer.bex_motion_page_enter_ms, R.integer.bex_motion_page_exit_ms,
        R.fraction.bex_motion_page_enter_alpha, R.fraction.bex_motion_page_exit_alpha)
    val drawer @Composable get() = pair(R.integer.bex_motion_drawer_enter_ms, R.integer.bex_motion_drawer_exit_ms,
        R.fraction.bex_motion_drawer_enter_alpha, R.fraction.bex_motion_drawer_exit_alpha)
    val menu @Composable get() = pair(R.integer.bex_motion_menu_enter_ms, R.integer.bex_motion_menu_exit_ms,
        R.fraction.bex_motion_menu_enter_alpha, R.fraction.bex_motion_menu_exit_alpha)
    val welcome @Composable get() = pair(R.integer.bex_motion_welcome_enter_ms, R.integer.bex_motion_welcome_exit_ms,
        R.fraction.bex_motion_welcome_enter_alpha, R.fraction.bex_motion_welcome_exit_alpha)
    val control @Composable get() = menu
    val logoStartScale @Composable get() = BexAppearanceValue.fraction(R.fraction.bex_motion_logo_start_scale)
    val addIconRotation @Composable get() = BexAppearanceValue.integer(R.integer.bex_motion_add_icon_rotation_degrees).toFloat()
    val chevronRotation @Composable get() = BexAppearanceValue.integer(R.integer.bex_motion_chevron_rotation_degrees).toFloat()
    val scrimAlpha @Composable get() = BexAppearanceValue.fraction(R.fraction.bex_motion_scrim_max_alpha)
    val loading @Composable get() = infiniteRepeatable(
        tween<Float>(BexAppearanceValue.integer(R.integer.bex_motion_loading_cycle_ms), easing = LinearEasing),
    )
}
@Composable
private fun pair(enter: Int, exit: Int, enterAlphaResource: Int, exitAlphaResource: Int): BexMotionPair {
    val resources = LocalResources.current
    val enterAlpha = resources.getFraction(enterAlphaResource, 1, 1)
    val exitAlpha = resources.getFraction(exitAlphaResource, 1, 1)
    val enterMillis = BexAppearanceValue.integer(enter)
    val exitMillis = BexAppearanceValue.integer(exit)
    val enterX1 = BexAppearanceValue.fraction(R.fraction.bex_motion_enter_x1)
    val enterY1 = BexAppearanceValue.fraction(R.fraction.bex_motion_enter_y1)
    val enterX2 = BexAppearanceValue.fraction(R.fraction.bex_motion_enter_x2)
    val enterY2 = BexAppearanceValue.fraction(R.fraction.bex_motion_enter_y2)
    val exitX1 = BexAppearanceValue.fraction(R.fraction.bex_motion_exit_x1)
    val exitY1 = BexAppearanceValue.fraction(R.fraction.bex_motion_exit_y1)
    val exitX2 = BexAppearanceValue.fraction(R.fraction.bex_motion_exit_x2)
    val exitY2 = BexAppearanceValue.fraction(R.fraction.bex_motion_exit_y2)
    return remember(enterAlpha, exitAlpha, enterMillis, exitMillis, enterX1, enterY1, enterX2, enterY2, exitX1, exitY1, exitX2, exitY2) {
        require(listOf(enterX1, enterX2, exitX1, exitX2).all { it in 0f..1f })
        BexMotionPair(enterMillis, exitMillis, CubicBezierEasing(enterX1, enterY1, enterX2, enterY2),
            CubicBezierEasing(exitX1, exitY1, exitX2, exitY2), enterAlpha, exitAlpha)
    }
}
