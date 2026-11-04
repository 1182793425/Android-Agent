package com.agentlab.bex.layer02_ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow

/** 标题、纵向选项、说明与右侧勾选统一排版；业务菜单只提供内容。 */
@Composable
fun BexMenuHeading(title: String) {
    BexText(title, Modifier.fillMaxWidth().padding(horizontal = BexStyle.md, vertical = BexStyle.sm),
        style = BexTheme.caption, color = BexTheme.colors.muted)
}

@Composable
fun BexMenuItem(
    label: String, onClick: () -> Unit, modifier: Modifier = Modifier,
    subtitle: String? = null, selected: Boolean = false, enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null, trailing: (@Composable () -> Unit)? = null,
) {
    val colors = BexTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val hovered by interactions.collectIsHoveredAsState()
    Row(modifier.fillMaxWidth().heightIn(min = BexStyle.menuRow)
        .clip(BexShapes.active)
        .background(if (selected || pressed || hovered) colors.selected else androidx.compose.ui.graphics.Color.Transparent)
        .semantics { this.selected = selected }
        .hoverable(interactions, enabled)
        .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = BexStyle.md, vertical = BexStyle.sm), verticalAlignment = Alignment.CenterVertically) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(BexStyle.md))
        }
        Column(Modifier.weight(1f)) {
            BexText(label, color = if (enabled) colors.text else colors.muted,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) BexText(subtitle, style = BexTheme.caption, color = colors.muted,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (selected || trailing != null) {
            Spacer(Modifier.width(BexStyle.md))
            if (trailing != null) trailing() else BexIcon(com.agentlab.bex.R.drawable.ic_check, null)
        }
    }
}
