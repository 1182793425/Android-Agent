package com.agentlab.bex.layer01_execution

import androidx.compose.runtime.*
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

    private fun window(bottom: Boolean, content: @Composable () -> Unit): AutoCloseable {
        val service =
            checkNotNull(ScreenAccessibilityService.active) { "ACCESSIBILITY_DISCONNECTED" }
        val owner = Owner()
        val view = ComposeView(service)
        view.setViewTreeLifecycleOwner(owner)
        view.setViewTreeSavedStateRegistryOwner(owner)
        view.setContent {
            val state by runtime.state.collectAsState()
            BexDisplayMode(state.settings.themeMode, {}) {
                BexLanguage(state.settings.language) {
                    BexAppearance(state.settings.appearance) { BexTheme { content() } }
                }
            }
        }
        val window =
            try {
                ScreenOverlayWindow.attach(view, bottom)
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
        runCatching { controls?.close() }
        controls = null
        if (task == null || ScreenAccessibilityService.active == null) return
        controls =
            window(false) { com.agentlab.bex.layer02_ui.chat.ScreenFloatingControls(runtime) }
    }
}
