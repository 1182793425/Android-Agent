package com.agentlab.bex.layer01_execution

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.*
import androidx.savedstate.*
import com.agentlab.bex.layer02_ui.chat.ActionConfirmationInput
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer05_androidapi.screen.*
import com.agentlab.bex.layer06_common.model.*

/** 装配独立浮层的组合生命周期，批准不切换前台应用，不破坏正在观察的目标窗口。 */
class ScreenOverlayController(private val runtime: ExecutionRuntime) {
    private class Owner : LifecycleOwner, SavedStateRegistryOwner {
        private val registry = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle
            get() = registry

        override val savedStateRegistry: SavedStateRegistry
            get() = saved.savedStateRegistry

        init {
            saved.performAttach()
            saved.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun destroy() {
            registry.currentState = Lifecycle.State.DESTROYED
        }
    }

    private var controls: AutoCloseable? = null
    private var controlsTaskId: String? = null
    private var resultWindow: AutoCloseable? = null
    /** 截图期间把接管浮层画成透明，避免边框和胶囊被送进模型输入。 */
    private val captureHidden = mutableStateOf(false)

    private fun window(bottom: Boolean, perimeter: Boolean = false, content: @Composable (List<Float>?) -> Unit): AutoCloseable {
        val service =
            checkNotNull(ScreenAccessibilityService.active) { "ACCESSIBILITY_DISCONNECTED" }
        val owner = Owner()
        val view = ComposeView(service)
        var corners by mutableStateOf<List<Float>?>(null)
        view.setViewTreeLifecycleOwner(owner)
        view.setViewTreeSavedStateRegistryOwner(owner)
        view.setContent {
            val state by runtime.state.collectAsState()
            BexDisplayMode(state.settings.themeMode, {}) {
                BexLanguage(state.settings.language) {
                    BexAppearance(state.settings.appearance) { BexTheme { content(corners) } }
                }
            }
        }
        val window =
            try {
                ScreenOverlayWindow.attach(view, bottom, perimeter) { corners = it }
            } catch (e: Exception) {
                view.disposeComposition()
                owner.destroy()
                throw e
            }
        return AutoCloseable {
            try {
                window.close()
            } finally {
                view.disposeComposition()
                owner.destroy()
            }
        }
    }

    fun approval(request: ActionConfirmation): AutoCloseable? {
        if (
            runtime.screen.state.value?.conversation != request.conversationId ||
                ScreenAccessibilityService.active == null
        )
            return null
        val root = ScreenAccessibilityService.active?.rootInActiveWindow
        try {
            if (root?.packageName?.toString() == ScreenAccessibilityService.active?.packageName)
                return null
        } finally {
            root?.recycle()
        }
        return window(true) {
            ActionConfirmationInput(request, true, runtime::resolveScreenConfirmation)
        }
    }

    fun controls(task: ScreenTaskState?) {
        val running = task?.takeIf { it.phase == ScreenTaskPhase.RUNNING }
        if (running == null) {
            runCatching { controls?.close() }
            controls = null
            controlsTaskId = null
            return
        }
        // 同一任务的步骤变化只更新胶囊文字，不重建浮层窗口。
        if (controls != null && controlsTaskId == running.id) return
        runCatching { controls?.close() }
        controlsTaskId = running.id
        controls = runCatching {
            window(false, perimeter = true) {
                // 步骤由协作器单独发布，订阅状态即可，不需要重建窗口。
                val current by runtime.screen.state.collectAsState()
                com.agentlab.bex.layer02_ui.chat.ScreenTakeoverOverlay(current, it, visible = !captureHidden.value)
            }
        }.onFailure {
            ExecutionLog.record(running.conversation, stage = "screen-overlay", outcome = "FAILED", error = it)
        }.getOrNull()
    }

    /** 截图窗口期隐藏接管浮层的绘制，不改动任务与窗口生命周期。 */
    fun capture(hidden: Boolean) {
        captureHidden.value = hidden
    }

    /** 任务收尾的结果卡片；payload 为空表示关闭当前卡片。 */
    fun result(notice: ScreenResultNotice?): AutoCloseable? {
        runCatching { resultWindow?.close() }
        resultWindow = null
        if (notice == null) return null
        resultWindow = window(true) {
            com.agentlab.bex.layer02_ui.chat.ScreenResultCard(
                notice,
                onReturnToApp = { runtime.screen.dismissResult(true) },
                onDismiss = { runtime.screen.dismissResult(false) },
                modifier = Modifier.fillMaxWidth().padding(BexStyle.lg),
            )
        }
        return resultWindow
    }
}
