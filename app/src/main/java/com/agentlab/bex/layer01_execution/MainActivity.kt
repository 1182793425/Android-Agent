package com.agentlab.bex.layer01_execution

import android.os.Bundle
import com.agentlab.bex.layer03_androidapi.ExternalLinkApi
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.agentlab.bex.layer02_ui.components.BexTheme
import com.agentlab.bex.layer02_ui.components.BexAppearance
import com.agentlab.bex.layer02_ui.components.BexLanguage
import com.agentlab.bex.layer05_common.model.UiLanguage
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

/** 应用入口：开启全面屏显示，并托管 Compose 界面。 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val runtime = (application as BexApplication).runtime
            val externalLinks = remember { ExternalLinkApi(this@MainActivity) }
            val appearanceAndLanguage by remember(runtime) {
                runtime.state.map { it.settings.language to it.settings.appearance }.distinctUntilChanged()
            }.collectAsState(initial = UiLanguage.CN to emptyMap<String, Float>())
            BexLanguage(appearanceAndLanguage.first) {
                BexAppearance(appearanceAndLanguage.second) {
                    BexTheme { com.agentlab.bex.layer02_ui.BexApp(runtime, onOpenSource = externalLinks::openProjectSource, onOpenWebPage = externalLinks::openWebPage) }
                }
            }
        }
    }
}
