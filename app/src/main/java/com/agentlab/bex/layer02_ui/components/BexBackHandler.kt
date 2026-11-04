package com.agentlab.bex.layer02_ui.components

import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.*

/** 在下一次重组提交前也能读取最新导航意图；没有可关闭层级时正常交还系统。 */
@Composable
fun BexBackHandler(consume: () -> Boolean) {
    val dispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher ?: return
    val latest by rememberUpdatedState(consume)
    DisposableEffect(dispatcher) {
        val callback = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (latest()) return
                isEnabled = false
                try { dispatcher.onBackPressed() } finally { isEnabled = true }
            }
        }
        dispatcher.addCallback(callback)
        onDispose { callback.remove() }
    }
}
