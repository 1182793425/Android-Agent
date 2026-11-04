package com.agentlab.bex.layer02_ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.colorResource
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import com.agentlab.bex.R

/** 品牌、最近标题与底栏固定；只有最近列表在内容溢出时允许滚动。 */
@Composable
fun BexSidebar(
    recentTitle: String,
    header: @Composable () -> Unit,
    recent: LazyListScope.() -> Unit,
    footer: @Composable RowScope.() -> Unit,
) {
    val listState = rememberLazyListState()
    val overflowing by remember(listState) {
        derivedStateOf { listState.canScrollForward || listState.canScrollBackward }
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxWidth().padding(horizontal = BexStyle.xl, vertical = BexStyle.lg)) {
            header()
            Spacer(Modifier.height(BexStyle.lg))
            BexText(recentTitle, Modifier.padding(vertical = BexStyle.sm), BexTheme.caption, BexTheme.colors.muted)
        }
        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            state = listState,
            userScrollEnabled = overflowing,
            overscrollEffect = null,
            contentPadding = PaddingValues(start = BexStyle.activeInset, end = BexStyle.activeInset, bottom = BexStyle.activeInset),
            content = recent,
        )
        BexDivider()
        Row(Modifier.fillMaxWidth().padding(horizontal = BexStyle.activeInset, vertical = BexStyle.activeInset),
            verticalAlignment = Alignment.CenterVertically, content = footer)
    }
}

@Composable
fun BexSidebarBrand(greeting: String, emoji: String? = null, onLogoClick: () -> Unit) {
    val description = androidx.compose.ui.res.stringResource(R.string.sidebar_about)
    val interactions = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(BexStyle.touch).semantics { contentDescription = description }
            .clickable(interactionSource = interactions, indication = null, role = Role.Button, onClick = onLogoClick),
            contentAlignment = Alignment.Center) {
            if (!emoji.isNullOrBlank()) {
                BexText(emoji, style = BexTheme.title, maxLines = 1)
            } else {
                Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null,
                    modifier = Modifier.size(BexStyle.control).clip(BexShapes.circle)
                        .background(colorResource(R.color.ic_launcher_background)))
            }
        }
        Spacer(Modifier.width(BexStyle.md))
        BexText(greeting, Modifier.weight(1f), style = BexTheme.body,
            maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun BexSidebarAction(label: String, icon: Int, onClick: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, subtitle: String? = null) {
    BexMenuItem(label, onClick, modifier, subtitle = subtitle, enabled = enabled,
        leading = { BexIcon(icon, null, tint = BexTheme.colors.muted) })
}

/** 最近会话的长按操作由业务层决定，例如删除确认；不在每行重复展示文字按钮。 */
@Composable
fun BexSidebarRecent(title: String, time: String?, selected: Boolean, onClick: () -> Unit, onLongClick: (() -> Unit)?) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val colors = BexTheme.colors
    Row(Modifier.fillMaxWidth().heightIn(min = BexStyle.menuRow).clip(BexShapes.active)
        .background(if (selected || pressed) colors.selected else androidx.compose.ui.graphics.Color.Transparent)
        .semantics { this.selected = selected }
        .combinedClickable(interactionSource = interaction, indication = null, role = Role.Button,
            onClick = onClick, onLongClick = onLongClick)
        .padding(horizontal = BexStyle.xl - BexStyle.activeInset, vertical = BexStyle.sm), verticalAlignment = Alignment.CenterVertically) {
        BexText(title, Modifier.weight(1f), style = BexTheme.body,
            maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (time != null) {
            Spacer(Modifier.width(BexStyle.md))
            BexText(time, style = BexTheme.caption, color = colors.muted, maxLines = 1)
        }
    }
}
