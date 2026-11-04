package com.agentlab.bex.layer02_ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

enum class BexMenuPlacement { ABOVE, BELOW }

/** 以整个输入框为锚点，在其上方展开等宽菜单；不夺走编辑器焦点或关闭输入法。 */
@Composable
fun BexInputMenu(widthPx: Int, expanded: Boolean, dismissOnClickOutside: Boolean = true, onDismiss: () -> Unit, onExited: () -> Unit,
    placement: BexMenuPlacement = BexMenuPlacement.ABOVE, focusable: Boolean = false,
    lazyContent: (LazyListScope.() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit) {
    val density = LocalDensity.current
    val menuGap = BexStyle.sm
    val gap = with(density) { menuGap.roundToPx() }
    val scroll = rememberScrollState()
    val lazyScroll = rememberLazyListState()
    val scrollbarWidth = BexStyle.stroke
    val thumbMinimum = BexStyle.control
    val scrollbarColor = BexTheme.colors.muted
    val position = remember(gap, placement) {
        object : PopupPositionProvider {
            override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize,
                layoutDirection: LayoutDirection, popupContentSize: IntSize): IntOffset {
                val below = anchorBounds.bottom + gap
                val above = anchorBounds.top - popupContentSize.height - gap
                val top = if (placement == BexMenuPlacement.BELOW && below + popupContentSize.height <= windowSize.height) below else above
                return IntOffset(anchorBounds.left.coerceIn(0, (windowSize.width - popupContentSize.width).coerceAtLeast(0)),
                    top.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)))
            }
        }
    }
    val motion = BexMotion.menu
    val visibility = remember { MutableTransitionState(false) }
    visibility.targetState = expanded
    val transition = rememberTransition(visibility, label = "input menu")
    val progress = transition.animateFloat(transitionSpec = { motion.spec(targetState) }, label = "menu progress") {
        if (it) 1f else 0f
    }
    val opacity = transition.animateFloat(transitionSpec = { motion.spec(targetState) }, label = "menu opacity") {
        motion.alpha(it)
    }
    BackHandler(enabled = expanded, onBack = onDismiss)
    val latestOnExited by rememberUpdatedState(onExited)
    LaunchedEffect(visibility.isIdle, visibility.currentState, expanded) {
        if (visibility.isIdle && !visibility.currentState && !expanded) latestOnExited()
    }
    if (visibility.currentState || visibility.targetState || !visibility.isIdle) Popup(popupPositionProvider = position, onDismissRequest = onDismiss,
        properties = PopupProperties(focusable = focusable, clippingEnabled = true, dismissOnClickOutside = dismissOnClickOutside)) {
        BexPanel(
            Modifier.width(with(density) { widthPx.toDp() }).heightIn(max = BexStyle.menuMax)
                .graphicsLayer { alpha = opacity.value; translationY = gap * (1f - progress.value) * if (placement == BexMenuPlacement.ABOVE) 1f else -1f }
                .pointerInput(expanded) {
                    awaitPointerEventScope {
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (!expanded) event.changes.forEach { it.consume() }
                        }
                    }
                },
            color = BexTheme.colors.panel, shape = BexShapes.panel,
            border = BorderStroke(BexStyle.border, BexTheme.colors.border),
        ) {
            if (lazyContent != null) {
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = BexStyle.menuMax), state = lazyScroll,
                    contentPadding = PaddingValues(BexStyle.activeInset), content = lazyContent)
            } else Box(Modifier.drawWithContent {
                drawContent()
                if (scroll.maxValue > 0) {
                    val thumbHeight = (size.height * size.height / (size.height + scroll.maxValue))
                        .coerceAtLeast(thumbMinimum.toPx()).coerceAtMost(size.height)
                    val top = (size.height - thumbHeight) * scroll.value / scroll.maxValue
                    val width = scrollbarWidth.toPx()
                    drawRoundRect(scrollbarColor.copy(alpha = 0.5f),
                        topLeft = Offset(size.width - width, top), size = Size(width, thumbHeight), cornerRadius = CornerRadius(width))
                }
            }) {
                Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(BexStyle.activeInset), content = content)
            }
        }
    }
}
