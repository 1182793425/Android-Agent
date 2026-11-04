package com.agentlab.bex.layer02_ui.components

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 单个弹层的层级状态机；切换菜单必须等待当前退出，退出内容保持快照避免高度突变。 */
@Stable
class BexMenuState {
    var current by mutableStateOf<BexComposerMenu?>(null)
        private set
    var expanded by mutableStateOf(false)
        private set
    private var pending by mutableStateOf<BexComposerMenu?>(null)

    /** 按最后一次用户意图切换，不排队保存重复的打开操作。 */
    fun toggle(menu: BexComposerMenu) {
        val visible = current
        when {
            visible == null -> { current = menu; expanded = true }
            visible.id == menu.id -> {
                // 当前菜单再次点击就反向；切换期间点回原按钮则取消待切换菜单。
                expanded = if (pending != null) true else !expanded
                pending = null
            }
            pending?.id == menu.id -> { pending = null; expanded = false }
            else -> { pending = menu; expanded = false }
        }
    }

    /** Navigate inside a menu group with the same exit/enter lifecycle as top-level menus. */
    fun navigate(menu: BexComposerMenu) {
        if (pending?.id == menu.id) return
        when {
            current == null -> { current = menu; expanded = true }
            current?.id == menu.id -> { pending = null; expanded = true }
            else -> { pending = menu; expanded = false }
        }
    }
    fun isRequestedGroup(id: String): Boolean {
        val requested = if (expanded) current?.id else pending?.id
        return requested == id || requested?.startsWith("$id/") == true
    }

    /** 图标、背景与无障碍状态统一读取同一目标状态。 */
    fun isRequested(id: String): Boolean = if (expanded) current?.id == id else pending?.id == id
    fun dismiss() { pending = null; expanded = false }
    fun exited(id: String) {
        // 关闭中再次展开时，忽略旧的退出完成回调。
        if (expanded || current?.id != id) return
        current = pending
        pending = null
        expanded = current != null
    }
    fun reset() { current = null; pending = null; expanded = false }
}
