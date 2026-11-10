package com.agentlab.bex.layer05_androidapi.screen

import android.graphics.PixelFormat
import android.os.Build
import android.view.*
import android.widget.FrameLayout
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner

/** 原生层只挂载由 UI 层提供的视图，不持有对话或批准业务。 */
object ScreenOverlayWindow {
    fun attach(view: View, bottom: Boolean, perimeter: Boolean = false, onCorners: (List<Float>?) -> Unit = {}): AutoCloseable {
        val service =
            checkNotNull(ScreenAccessibilityService.active) { "ACCESSIBILITY_DISCONNECTED" }
        val manager = service.getSystemService(WindowManager::class.java)
        // Insets 监听由原生外层持有，避免 ComposeView 自己的监听器替换圆角数据回调。
        val lifecycleOwner = checkNotNull(view.findViewTreeLifecycleOwner()) { "OVERLAY_LIFECYCLE_OWNER_REQUIRED" }
        val savedStateOwner = checkNotNull(view.findViewTreeSavedStateRegistryOwner()) { "OVERLAY_SAVED_STATE_OWNER_REQUIRED" }
        val host = FrameLayout(service).apply {
            // WindowRecomposer 从窗口根查找Owner，外层和ComposeView必须共享同一生命周期。
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(savedStateOwner)
            addView(view, FrameLayout.LayoutParams(
                if (perimeter || bottom) FrameLayout.LayoutParams.MATCH_PARENT else FrameLayout.LayoutParams.WRAP_CONTENT,
                if (perimeter) FrameLayout.LayoutParams.MATCH_PARENT else FrameLayout.LayoutParams.WRAP_CONTENT,
            ))
        }
        fun updateCorners(localInsets: WindowInsets?) {
            if (!perimeter) return
            if (Build.VERSION.SDK_INT < 31) {
                onCorners(null)
                return
            }
            // 全屏边框使用显示区域的物理像素半径，不采用被系统栏或局部窗口裁剪后的圆角。
            val displayInsets = manager.maximumWindowMetrics.windowInsets
            val positions = listOf(RoundedCorner.POSITION_TOP_LEFT, RoundedCorner.POSITION_TOP_RIGHT,
                RoundedCorner.POSITION_BOTTOM_RIGHT, RoundedCorner.POSITION_BOTTOM_LEFT)
            onCorners(positions.map { position ->
                (displayInsets.getRoundedCorner(position) ?: localInsets?.getRoundedCorner(position))
                    ?.radius?.toFloat() ?: 0f
            })
        }
        val params =
            WindowManager.LayoutParams(
                if (bottom || perimeter) WindowManager.LayoutParams.MATCH_PARENT
                else WindowManager.LayoutParams.WRAP_CONTENT,
                if (perimeter) WindowManager.LayoutParams.MATCH_PARENT else WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT,
            )
        if (perimeter) {
            params.flags = params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS
            params.softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_NOTHING
            if (Build.VERSION.SDK_INT >= 30) {
                params.setFitInsetsTypes(0)
                params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= 28) {
                params.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            host.setOnApplyWindowInsetsListener { _, insets ->
                updateCorners(insets)
                insets
            }
            host.addOnLayoutChangeListener { _, left, top, right, bottomEdge, oldLeft, oldTop, oldRight, oldBottom ->
                if (right - left != oldRight - oldLeft || bottomEdge - top != oldBottom - oldTop)
                    updateCorners(host.rootWindowInsets)
            }
            host.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        params.gravity = if (bottom) Gravity.BOTTOM else Gravity.TOP or Gravity.END
        updateCorners(null)
        manager.addView(host, params)
        if (perimeter) host.requestApplyInsets()
        return AutoCloseable { if (host.isAttachedToWindow) manager.removeViewImmediate(host) }
    }
}
