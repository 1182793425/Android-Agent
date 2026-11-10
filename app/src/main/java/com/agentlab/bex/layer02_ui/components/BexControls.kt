package com.agentlab.bex.layer02_ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

@Composable
fun BexText(
    text: String, modifier: Modifier = Modifier, style: TextStyle = BexTheme.body,
    color: Color = BexTheme.colors.text, maxLines: Int = Int.MAX_VALUE,
    overflow: TextOverflow = TextOverflow.Clip, textAlign: TextAlign? = null,
) = BasicText(text, modifier, style.copy(fontWeight = BexTheme.defaultWeight, color = color, textAlign = textAlign ?: TextAlign.Unspecified),
    overflow = overflow, maxLines = maxLines)

@Composable
fun BexPanel(
    modifier: Modifier = Modifier, color: Color = BexTheme.colors.background,
    shape: Shape = BexShapes.rectangle, border: BorderStroke? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.then(if (shape == BexShapes.rectangle) Modifier else Modifier.clip(shape)).background(color).then(if (border != null) Modifier.border(border, shape) else Modifier),
        content = content)
}

/** 点击反馈局限于按钮自身；无涟漪、阴影或尺寸动画。保留焦点、键盘和无障碍点击能力。 */
@Composable
fun BexButton(
    onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    filled: Boolean = false, selected: Boolean = false, content: @Composable RowScope.() -> Unit,
) {
    val colors = BexTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val background = when {
        filled -> colors.accent.copy(alpha = if (!enabled) 0.35f else if (pressed) 0.8f else 1f)
        pressed || selected -> colors.selected
        else -> Color.Transparent
    }
    Row(modifier.defaultMinSize(minWidth = BexStyle.touch, minHeight = BexStyle.touch)
        .clip(BexShapes.active).background(background)
        .semantics { this.selected = selected }
        .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .padding(horizontal = BexStyle.md, vertical = BexStyle.sm),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically, content = content)
}

@Composable
fun BexIcon(resource: Int, description: String?, modifier: Modifier = Modifier, tint: Color = BexTheme.colors.text) {
    Image(painterResource(resource), description, modifier.size(BexStyle.icon), colorFilter = ColorFilter.tint(tint))
}

@Composable
fun BexHeader(
    title: String? = null, onTitleClick: (() -> Unit)? = null,
    leading: @Composable () -> Unit = {}, trailing: @Composable () -> Unit = {},
    center: (@Composable () -> Unit)? = null,
) {
    Row(Modifier.fillMaxWidth().heightIn(min = BexStyle.header).padding(horizontal = BexStyle.sm), verticalAlignment = Alignment.CenterVertically) {
        leading()
        Box(Modifier.weight(1f)) {
            if (center != null) center()
            else if (title != null) {
                if (onTitleClick == null) BexText(title, Modifier.padding(horizontal = BexStyle.sm), BexTheme.heading)
                else BexButton(onTitleClick) { BexText(title, style = BexTheme.heading) }
            }
        }
        trailing()
    }
}

@Composable
fun BexDivider() { Box(Modifier.fillMaxWidth().height(BexStyle.border).background(BexTheme.colors.border)) }

/** 设置输入框使用 Foundation 编辑器；仅编辑器及其直属状态订阅输入变化。 */
@Composable
fun BexField(value: String, onValueChange: (String) -> Unit, label: String, secret: Boolean = false,
    keyboardType: KeyboardType = if (secret) KeyboardType.Password else KeyboardType.Text,
    singleLine: Boolean = true, enabled: Boolean = true, helper: String? = null) {
    val colors = BexTheme.colors
    BexFormField(label, helper = helper) {
        BasicTextField(
            value = value, onValueChange = onValueChange, singleLine = singleLine, enabled = enabled,
            minLines = 1, maxLines = if (singleLine) 1 else 8,
            modifier = Modifier.fillMaxWidth(),
            textStyle = BexTheme.body.copy(color = colors.text), cursorBrush = SolidColor(colors.text),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            decorationBox = { editor ->
                // 最小触控高度由外框承担，不能传给文字编辑器制造多余的内部留白。
                BexInputSurface(alignment = if (singleLine) Alignment.CenterStart else Alignment.TopStart) {
                    editor()
                }
            },
        )
    }
}

/** 圆形与文字按钮共享尺寸；紧凑规格仅由需要缩小的工具栏显式启用。 */
@Composable
fun BexToolButton(
    onClick: () -> Unit, description: String, modifier: Modifier = Modifier,
    enabled: Boolean = true, filled: Boolean = false, circular: Boolean = false, expanded: Boolean? = null, busy: Boolean = false,
    compact: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val stateLabel = expanded?.let { stringResource(if (it) R.string.control_expanded else R.string.control_collapsed) }
    val colors = BexTheme.colors
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val shape = if (circular) BexShapes.circle else BexShapes.active
    val touchSize = if (compact) BexStyle.compactTouch else BexStyle.touch
    val controlSize = if (compact) BexStyle.compactControl else BexStyle.control
    val background = when {
        filled -> colors.accent.copy(alpha = if (!enabled) 0.35f else if (pressed) 0.8f else 1f)
        pressed || expanded == true -> colors.selected
        else -> colors.selected.copy(alpha = 0.45f)
    }
    Box(modifier.heightIn(min = touchSize).widthIn(min = touchSize)
        .semantics {
            contentDescription = description
            if (stateLabel != null) stateDescription = stateLabel
        }
        .clickable(interactionSource = interactions, indication = null, enabled = enabled && !busy, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center) {
        Row(Modifier.then(if (circular) Modifier.size(controlSize) else Modifier.heightIn(min = controlSize))
            .clip(shape).background(background)
            .then(if (circular) Modifier else Modifier.padding(horizontal = if (compact) BexStyle.sm else BexStyle.md, vertical = BexStyle.xs)),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center, content = content)
    }
}

@Composable
fun BexCircleButton(
    onClick: () -> Unit, description: String, modifier: Modifier = Modifier,
    enabled: Boolean = true, filled: Boolean = false, expanded: Boolean? = null, compact: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    BexToolButton(onClick, description, modifier, enabled, filled, circular = true, expanded = expanded, compact = compact) {
        Box(contentAlignment = Alignment.Center, content = content)
    }
}
