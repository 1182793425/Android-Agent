package com.agentlab.bex.layer02_ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.agentlab.bex.R

@Immutable
data class BexColors(
    val background: Color, val panel: Color, val text: Color, val muted: Color,
    val border: Color, val selected: Color, val codeBlock: Color, val quoteBlock: Color, val diagramBlock: Color,
    val accent: Color, val onAccent: Color, val error: Color, val brand: Color,
)
private val LocalBexColors = staticCompositionLocalOf<BexColors> { error("BexTheme is required") }
object BexTheme {
    val defaultWeight = FontWeight.Normal
    val colors: BexColors @Composable get() = LocalBexColors.current
    val title @Composable get() = TextStyle(fontSize = textSize(R.dimen.bex_text_title), lineHeight = lineSize(R.dimen.bex_line_title, R.dimen.bex_text_title), fontWeight = defaultWeight)
    val heading @Composable get() = TextStyle(fontSize = textSize(R.dimen.bex_text_heading), lineHeight = lineSize(R.dimen.bex_line_body, R.dimen.bex_text_heading), fontWeight = defaultWeight)
    val body @Composable get() = TextStyle(fontSize = textSize(R.dimen.bex_text_body), lineHeight = lineSize(R.dimen.bex_line_body, R.dimen.bex_text_body), fontWeight = defaultWeight)
    val caption @Composable get() = TextStyle(fontSize = textSize(R.dimen.bex_text_small), lineHeight = lineSize(R.dimen.bex_line_small, R.dimen.bex_text_small), fontWeight = defaultWeight)
    val code @Composable get() = TextStyle(fontSize = textSize(R.dimen.bex_text_code), lineHeight = lineSize(R.dimen.bex_line_code, R.dimen.bex_text_code), fontFamily = FontFamily.Monospace, fontWeight = defaultWeight)
    val control @Composable get() = caption
    // 占位符和编辑内容必须共享完整样式，不分别依赖各自控件的默认字体度量。
    val editor @Composable get() = body.copy(
        fontFamily = FontFamily.Default,
        fontWeight = defaultWeight,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

}
@Composable
fun BexTheme(content: @Composable () -> Unit) {
    val colors = BexColors(
        colorResource(R.color.bex_background), colorResource(R.color.bex_panel), colorResource(R.color.bex_text),
        colorResource(R.color.bex_muted), colorResource(R.color.bex_border), colorResource(R.color.bex_selected),
        colorResource(R.color.bex_markdown_code), colorResource(R.color.bex_markdown_quote), colorResource(R.color.bex_markdown_diagram),
        colorResource(R.color.bex_accent), colorResource(R.color.bex_on_accent), colorResource(R.color.bex_error), colorResource(R.color.bex_brand),
    )
    CompositionLocalProvider(LocalBexColors provides colors, content = content)
}

@Composable
private fun textSize(resource: Int): TextUnit = BexAppearanceValue.text(resource)
@Composable
private fun lineSize(line: Int, font: Int): TextUnit =
    (BexAppearanceValue.originalText(line).value + textSize(font).value - BexAppearanceValue.originalText(font).value).sp
