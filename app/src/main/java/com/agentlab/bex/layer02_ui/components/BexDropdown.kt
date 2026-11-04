package com.agentlab.bex.layer02_ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController

@Immutable
data class BexChoice(val id: String, val label: String)

/** The outlined field and popup share one outer anchor, before any content inset. */
@Composable
fun BexDropdown(value: String, selectedId: String, choices: List<BexChoice>, onSelect: (String) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, active: Boolean = true, title: String? = null) {
    var expanded by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(active, enabled) { if (!active || !enabled) expanded = false }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BexStyle.xs)) {
        if (title != null) BexMenuHeading(title)
        BexPanel(Modifier.fillMaxWidth(), color = BexTheme.colors.panel, shape = BexShapes.panel,
            border = BorderStroke(BexStyle.border, BexTheme.colors.border)) {
            // Measure the same visible outer frame used by the popup, not its inset menu row.
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                BexMenuItem(value, {
                    if (!expanded) { focus.clearFocus(); keyboard?.hide() }
                    expanded = !expanded
                }, modifier = Modifier.padding(BexStyle.activeInset), enabled = enabled && active,
                    trailing = { BexAnimatedMenuIcon(BexMenuIconKind.CHEVRON, expanded) })
                BexInputMenu(constraints.maxWidth, expanded, onDismiss = { expanded = false }, onExited = {},
                    placement = BexMenuPlacement.BELOW, focusable = true, lazyContent = {
                        items(choices, key = { it.id }, contentType = { "choice" }) { choice ->
                            BexMenuItem(choice.label, {
                                if (expanded) {
                                    expanded = false
                                    if (choice.id != selectedId) onSelect(choice.id)
                                }
                            }, selected = choice.id == selectedId, enabled = expanded)
                        }
                    }) {}
            }
        }
    }
}
