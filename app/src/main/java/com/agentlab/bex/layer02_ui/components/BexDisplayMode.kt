package com.agentlab.bex.layer02_ui.components

import android.content.res.Configuration
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.agentlab.bex.layer06_common.model.UiThemeMode

/** 仅覆盖应用资源的 night 标志，复用 values / values-night，不维护第二套代码颜色。 */
@Composable
fun BexDisplayMode(mode: UiThemeMode, onDarkChanged: (Boolean) -> Unit, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val night = when (mode) {
        UiThemeMode.SYSTEM -> configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        UiThemeMode.LIGHT -> Configuration.UI_MODE_NIGHT_NO
        UiThemeMode.DARK -> Configuration.UI_MODE_NIGHT_YES
    }
    val themed = remember(context, configuration, night) {
        context.createConfigurationContext(Configuration(configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        })
    }
    val notify by rememberUpdatedState(onDarkChanged)
    LaunchedEffect(night) { notify(night == Configuration.UI_MODE_NIGHT_YES) }
    CompositionLocalProvider(LocalContext provides themed, LocalConfiguration provides themed.resources.configuration,
        LocalResources provides themed.resources, content = content)
}
