package com.agentlab.bex.layer02_ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.dimensionResource
import com.agentlab.bex.R

/** 唯一的尺寸资源入口。所有布局、按钮、图标和间距只能选择这里的有限档位。 */
object BexStyle {
    private val spacingScale @Composable get() = lg.value / dimensionResource(R.dimen.bex_space_lg).value
    val activeInset @Composable get() = sm
    /** 表单文字基线与卡片内部菜单内容一致：卡片内缩加菜单行内边距。 */
    val formInset @Composable get() = activeInset + md
    /** 分组标题上下留白与页面分组间距一致，只复用已有档位。 */
    val sectionGap @Composable get() = lg
    /** 同一字段内的标签、控件与说明属于一个紧凑单元。 */
    val fieldGap @Composable get() = sm
    val radius @Composable get() = BexAppearanceValue.dimension(R.dimen.bex_corner_radius)
    val none @Composable get() = BexAppearanceValue.dimension(R.dimen.bex_space_none)
    val xs @Composable get() = dimensionResource(R.dimen.bex_space_xs) * spacingScale
    val sm @Composable get() = dimensionResource(R.dimen.bex_space_sm) * spacingScale
    val md @Composable get() = dimensionResource(R.dimen.bex_space_md) * spacingScale
    val lg @Composable get() = BexAppearanceValue.dimension(R.dimen.bex_space_lg)
    val xl @Composable get() = dimensionResource(R.dimen.bex_space_xl) * spacingScale
    val indent @Composable get() = dimensionResource(R.dimen.bex_space_indent) * spacingScale
    val touch @Composable get() = maxOf(dimensionResource(R.dimen.bex_touch_target), control + xs + xs)
    val control @Composable get() = BexAppearanceValue.dimension(R.dimen.bex_control_size)
    /** 聊天工具栏使用紧凑规格，保留图标所需空间，其他页面仍使用常规控件。 */
    val compactControl @Composable get() = (control - sm).coerceAtLeast(icon + xs * 2)
    val compactTouch @Composable get() = maxOf(control, compactControl)
    val icon @Composable get() = BexAppearanceValue.dimension(R.dimen.bex_icon_size)
    val brandLogo @Composable get() = dimensionResource(R.dimen.bex_brand_logo_size)
    val header @Composable get() = BexAppearanceValue.dimension(R.dimen.bex_header_height)
    val menuRow @Composable get() = BexAppearanceValue.dimension(R.dimen.bex_menu_row_height)
    val border @Composable get() = BexAppearanceValue.dimension(R.dimen.bex_border_width)
    val stroke @Composable get() = BexAppearanceValue.dimension(R.dimen.bex_stroke_width)
    val menuMax @Composable get() = BexAppearanceValue.dimension(R.dimen.bex_menu_max_height)
    val drawerMax @Composable get() = BexAppearanceValue.dimension(R.dimen.bex_drawer_max_width)
    val messageMax @Composable get() = BexAppearanceValue.dimension(R.dimen.bex_message_max_width)
    val contentMax @Composable get() = BexAppearanceValue.dimension(R.dimen.bex_content_max_width)
}
