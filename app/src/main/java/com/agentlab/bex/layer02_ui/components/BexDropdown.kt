package com.agentlab.bex.layer02_ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

@Immutable
data class BexChoice(val id: String, val label: String, val imageResource: Int? = null)

/** 输入框与浮层共用锚点；选项可附带保留原色的图片。 */
@Composable
fun BexDropdown(value: String, selectedId: String, choices: List<BexChoice>, onSelect: (String) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, active: Boolean = true, title: String? = null,
    helper: String? = null) {
    var expanded by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(active, enabled) { if (!active || !enabled) expanded = false }
    BexFormField(title, modifier, helper) {
        // 浮层锚定整个输入外框，选择值与输入文字使用相同的内容区域。
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            BexExpandableControl(value, expanded, {
                if (!expanded) { focus.clearFocus(); keyboard?.hide() }
                expanded = !expanded
            }, enabled = enabled && active,
                leading = choices.firstOrNull { it.id == selectedId }?.imageResource?.let { image -> { BexLogoImage(image) } })
            BexInputMenu(constraints.maxWidth, expanded, onDismiss = { expanded = false }, onExited = {},
                placement = BexMenuPlacement.BELOW, focusable = true, lazyContent = {
                    items(choices, key = { it.id }, contentType = { "choice" }) { choice ->
                        BexMenuItem(choice.label, {
                            if (expanded) {
                                expanded = false
                                if (choice.id != selectedId) onSelect(choice.id)
                            }
                        }, selected = choice.id == selectedId, enabled = expanded,
                            leading = choice.imageResource?.let { image -> { BexLogoImage(image) } })
                    }
                }) {}
        }
    }
}
