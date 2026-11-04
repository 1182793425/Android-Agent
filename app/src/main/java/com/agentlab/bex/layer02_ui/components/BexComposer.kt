package com.agentlab.bex.layer02_ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow

/** 输入容器只负责布局：编辑器、附件区、左右工具栏、菜单均为插槽。 */
@Composable
fun BexComposer(
    modifier: Modifier = Modifier,
    editor: @Composable () -> Unit,
    leading: @Composable RowScope.() -> Unit = {},
    trailing: @Composable RowScope.() -> Unit = {},
    accessories: @Composable ColumnScope.() -> Unit = {},
    popup: @Composable (anchorWidthPx: Int) -> Unit = {},
) {
    var width by remember { mutableIntStateOf(0) }
    Box(modifier.onSizeChanged { width = it.width }) {
        BexPanel(Modifier.fillMaxWidth(), shape = BexShapes.panel,
            border = BorderStroke(BexStyle.border, BexTheme.colors.border)) {
            Column(Modifier.padding(BexStyle.sm)) {
                Box(Modifier.fillMaxWidth().padding(BexStyle.sm)) { editor() }
                accessories()
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(BexStyle.xs)) {
                    leading()
                    Spacer(Modifier.weight(1f))
                    trailing()
                }
            }
        }
        if (width > 0) popup(width)
    }
}

/** 编辑状态由编辑器与占位符局部订阅；容器不读取输入内容。 */
@Composable
fun BexMessageEditor(state: TextFieldState, focusRequester: FocusRequester, hint: String) {
    val colors = BexTheme.colors
    val textStyle = BexTheme.editor.copy(color = colors.text)
    val minimumLineHeight = with(LocalDensity.current) { textStyle.lineHeight.toDp() }
    BasicTextField(state = state,
        modifier = Modifier.fillMaxWidth().heightIn(min = minimumLineHeight).focusRequester(focusRequester),
        textStyle = textStyle, cursorBrush = SolidColor(colors.text),
        lineLimits = TextFieldLineLimits.MultiLine(minHeightInLines = 1, maxHeightInLines = 6),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
        decorator = { editor ->
            Box {
                // 编辑器决定尺寸，占位符只覆盖绘制，不参与容器高度测量。
                editor()
                MessageHint(state, hint, textStyle, Modifier.matchParentSize())
            }
        })
}
@Composable
private fun MessageHint(state: TextFieldState, hint: String, textStyle: TextStyle, modifier: Modifier) {
    val empty by remember(state) { derivedStateOf { state.text.isEmpty() } }
    if (empty) BasicText(hint, modifier = modifier,
        style = textStyle.copy(color = BexTheme.colors.muted), maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** 新增菜单只注册 id、标题和内容，无需改动输入容器或菜单定位代码。 */
data class BexComposerMenu(val id: String, val title: String,
    val lazyContent: (LazyListScope.() -> Unit)? = null, val content: @Composable ColumnScope.() -> Unit)
