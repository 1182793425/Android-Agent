package com.agentlab.bex.layer05_androidapi.screen

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.AccessibilityEvent
import java.util.concurrent.atomic.AtomicLong

/** 不在服务中规划任务，不记录原始输入，不自动点击系统授权。 */
class ScreenAccessibilityService : AccessibilityService() {
    companion object {
        @Volatile
        var active: ScreenAccessibilityService? = null
            private set

        @Volatile var emergencyStop: (() -> Unit)? = null
        val epoch = AtomicLong()
        val windowEpoch = AtomicLong()
        @Volatile var observer: ((String, String, String) -> Unit)? = null
    }

    override fun onServiceConnected() {
        active = this
        epoch.incrementAndGet()
        windowEpoch.incrementAndGet()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.packageName?.toString() == packageName) return
        val inputMethod =
            runCatching {
                    android.provider.Settings.Secure.getString(
                            contentResolver,
                            android.provider.Settings.Secure.DEFAULT_INPUT_METHOD,
                        )
                        ?.substringBefore('/')
                }
                .getOrNull()
        if (event.packageName?.toString() == inputMethod) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) windowEpoch.incrementAndGet()
        if (
            event.eventType in
                setOf(
                    AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                    AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED,
                    AccessibilityEvent.TYPE_VIEW_SCROLLED,
                    AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
                )
        )
            epoch.incrementAndGet()
        if (
            event.eventType in
                setOf(
                    AccessibilityEvent.TYPE_VIEW_CLICKED,
                    AccessibilityEvent.TYPE_VIEW_LONG_CLICKED,
                    AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED,
                    AccessibilityEvent.TYPE_VIEW_SCROLLED,
                    AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
                )
        ) {
            val source = event.source
            try {
                observer?.invoke(
                    event.packageName?.toString().orEmpty(),
                    when (event.eventType) {
                        AccessibilityEvent.TYPE_VIEW_CLICKED -> "click"
                        AccessibilityEvent.TYPE_VIEW_LONG_CLICKED -> "long_click"
                        AccessibilityEvent.TYPE_VIEW_TEXT_CHANGED -> "set_text"
                        AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED -> "window_changed"
                        else -> "scroll"
                    },
                    source?.viewIdResourceName.orEmpty(),
                )
            } catch (e: Exception) {
                com.agentlab.bex.layer06_common.model.ExecutionLog.record(
                    stage = "screen-service-event",
                    outcome = "FAILED",
                    error = e,
                )
            } finally {
                @Suppress("DEPRECATION") source?.recycle()
            }
        }
    }

    override fun onKeyEvent(event: android.view.KeyEvent): Boolean {
        if (
            event.keyCode == android.view.KeyEvent.KEYCODE_BACK &&
                event.action == android.view.KeyEvent.ACTION_UP
        ) {
            val root = runCatching { rootInActiveWindow }.getOrNull()
            try {
                observer?.invoke(root?.packageName?.toString().orEmpty(), "back", "")
            } finally {
                root?.recycle()
            }
        }
        if (
            event.keyCode == android.view.KeyEvent.KEYCODE_VOLUME_DOWN &&
                (event.isLongPress || event.eventTime - event.downTime >= 800)
        ) {
            emergencyStop?.invoke()
            return false
        }
        return false
    }

    override fun onInterrupt() {
        epoch.incrementAndGet()
        windowEpoch.incrementAndGet()
        emergencyStop?.invoke()
    }

    override fun onDestroy() {
        emergencyStop?.invoke()
        if (active === this) active = null
        epoch.incrementAndGet()
        windowEpoch.incrementAndGet()
        super.onDestroy()
    }
}
