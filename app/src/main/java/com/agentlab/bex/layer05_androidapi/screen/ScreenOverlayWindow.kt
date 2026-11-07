package com.agentlab.bex.layer05_androidapi.screen

import android.graphics.PixelFormat
import android.view.*

/** 原生层只挂载由 UI 层提供的视图，不持有对话或批准业务。 */
object ScreenOverlayWindow {
    fun attach(view: View, bottom: Boolean): AutoCloseable {
        val service =
            checkNotNull(ScreenAccessibilityService.active) { "ACCESSIBILITY_DISCONNECTED" }
        val manager = service.getSystemService(WindowManager::class.java)
        val params =
            WindowManager.LayoutParams(
                if (bottom) WindowManager.LayoutParams.MATCH_PARENT
                else WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT,
            )
        params.gravity = if (bottom) Gravity.BOTTOM else Gravity.TOP or Gravity.END
        manager.addView(view, params)
        return AutoCloseable { if (view.isAttachedToWindow) manager.removeViewImmediate(view) }
    }
}
