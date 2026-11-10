package com.agentlab.bex.layer02_ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.agentlab.bex.R

/** 表单标签、输入内容、下方说明共用一条内容基线。 */
@Composable
fun BexFormLabel(text: String) {
    BexText(text, Modifier.fillMaxWidth().padding(horizontal = BexStyle.formInset),
        style = BexTheme.caption, color = BexTheme.colors.muted)
}

/** 辅助说明和校验结果始终放在其所属控件下方，不能充当下一个字段的前言。 */
@Composable
fun BexFormHint(text: String, color: Color = BexTheme.colors.muted) {
    BexText(text, Modifier.fillMaxWidth().padding(horizontal = BexStyle.formInset),
        style = BexTheme.caption, color = color)
}

@Composable
fun BexFormField(label: String?, modifier: Modifier = Modifier, helper: String? = null, content: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BexStyle.fieldGap)) {
        if (!label.isNullOrBlank()) BexFormLabel(label)
        content()
        if (!helper.isNullOrBlank()) BexFormHint(helper)
    }
}

/** 输入框与下拉选择框共用外框，不再套用菜单行的高度、背景和额外内缩。 */
@Composable
fun BexInputSurface(modifier: Modifier = Modifier, alignment: Alignment = Alignment.CenterStart,
    content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxWidth().heightIn(min = BexStyle.touch)
        .clip(BexShapes.panel)
        .border(BexStyle.border, BexTheme.colors.border, BexShapes.panel)
        .padding(horizontal = BexStyle.formInset, vertical = BexStyle.sm),
        contentAlignment = alignment, content = content)
}

/** 下拉框和折叠入口共用展示与交互，避免再出现单独的菜单行外观。 */
@Composable
fun BexExpandableControl(text: String, expanded: Boolean, onClick: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, leading: (@Composable () -> Unit)? = null) {
    val interactions = remember { MutableInteractionSource() }
    val expansionLabel = stringResource(if (expanded) R.string.control_expanded else R.string.control_collapsed)
    BexInputSurface(modifier.semantics { stateDescription = expansionLabel }
        .clickable(interactionSource = interactions, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(BexStyle.md))
            }
            BexText(text, Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.width(BexStyle.md))
            BexAnimatedMenuIcon(BexMenuIconKind.CHEVRON, expanded)
        }
    }
}

/** 高级选项使用与下拉选择一致的展开控件；状态仍由当前表单持有。 */
@Composable
fun BexDisclosure(title: String, expanded: Boolean, onToggle: () -> Unit, enabled: Boolean = true) {
    BexExpandableControl(title, expanded, onToggle, enabled = enabled)
}
