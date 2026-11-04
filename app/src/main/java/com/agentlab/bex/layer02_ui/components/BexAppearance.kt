package com.agentlab.bex.layer02_ui.components

import androidx.compose.runtime.*
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.res.integerResource
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.platform.LocalDensity

private val LocalAppearance = compositionLocalOf<Map<String, Float>> { emptyMap() }
@Composable
fun BexAppearance(values: Map<String, Float>, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAppearance provides values, content = content)
}
object BexAppearanceValue {
    @Composable private fun override(id: Int): Float? = LocalAppearance.current[LocalResources.current.getResourceEntryName(id)]
    @Composable fun dimension(id: Int) = override(id)?.dp ?: dimensionResource(id)
    @Composable fun integer(id: Int): Int = override(id)?.toInt() ?: integerResource(id)
    @Composable fun fraction(id: Int): Float = override(id) ?: LocalResources.current.getFraction(id, 1, 1)
    @Composable fun text(id: Int): TextUnit {
        override(id)?.let { return it.sp }
        val dimension = dimensionResource(id)
        return with(LocalDensity.current) { dimension.toSp() }
    }
    @Composable fun originalText(id: Int): TextUnit {
        val dimension = dimensionResource(id)
        return with(LocalDensity.current) { dimension.toSp() }
    }
}
