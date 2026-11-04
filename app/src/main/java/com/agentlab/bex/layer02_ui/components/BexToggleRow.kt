package com.agentlab.bex.layer02_ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role

/** Entire setting row is one switch target. The indicator shares the global control motion. */
@Composable
fun BexToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true) {
    val colors = BexTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val motion = BexMotion.control
    val progress = animateFloatAsState(if (checked) 1f else 0f, motion.spec(checked), label = "setting switch")
    val inset = BexStyle.xs
    val trackHeight = BexStyle.icon + inset * 2
    val trackWidth = trackHeight + BexStyle.sm * 2
    Row(modifier.fillMaxWidth().heightIn(min = BexStyle.menuRow).clip(BexShapes.active)
        .background(if (pressed) colors.selected else androidx.compose.ui.graphics.Color.Transparent)
        .toggleable(checked, interactionSource = interactions, indication = null, enabled = enabled,
            role = Role.Switch, onValueChange = onCheckedChange)
        .padding(horizontal = BexStyle.md, vertical = BexStyle.sm), verticalAlignment = Alignment.CenterVertically) {
        BexText(label, Modifier.weight(1f), color = if (enabled) colors.text else colors.muted)
        Spacer(Modifier.width(BexStyle.md))
        Canvas(Modifier.width(trackWidth).height(trackHeight)) {
            val value = progress.value
            val corner = CornerRadius(size.height / 2f)
            drawRoundRect(colors.selected, cornerRadius = corner)
            drawRoundRect(if (enabled) colors.accent else colors.muted, cornerRadius = corner, alpha = value)
            drawCircle(colors.muted, radius = (size.height - inset.toPx() * 2f) / 2f,
                center = Offset(size.height / 2f + (size.width - size.height) * value, size.height / 2f))
            drawCircle(colors.onAccent, radius = (size.height - inset.toPx() * 2f) / 2f,
                center = Offset(size.height / 2f + (size.width - size.height) * value, size.height / 2f), alpha = value)
        }
    }
}
