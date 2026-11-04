package com.agentlab.bex.layer02_ui.components

import android.content.res.Configuration
import android.os.LocaleList
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import com.agentlab.bex.layer05_common.model.UiLanguage
import java.util.Locale

/** 只切换应用界面语言，不修改手机语言，不重建 Activity 或丢失编辑状态。 */
@Composable
fun BexLanguage(language: UiLanguage, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val localized = remember(context, configuration, language) {
        context.createConfigurationContext(Configuration(configuration).apply {
            setLocales(LocaleList(Locale.forLanguageTag(language.tag)))
        })
    }
    CompositionLocalProvider(
        LocalContext provides localized,
        LocalConfiguration provides localized.resources.configuration,
        LocalResources provides localized.resources,
        content = content,
    )
}
