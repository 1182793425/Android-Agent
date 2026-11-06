package com.agentlab.bex.layer01_execution

import android.os.Bundle
import com.agentlab.bex.R
import com.agentlab.bex.layer05_androidapi.ExternalLinkApi
import com.agentlab.bex.layer05_androidapi.DisplayModeApi
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import android.graphics.Color
import com.agentlab.bex.layer02_ui.components.BexTheme
import com.agentlab.bex.layer02_ui.components.BexAppearance
import com.agentlab.bex.layer02_ui.components.BexLanguage
import com.agentlab.bex.layer02_ui.components.BexDisplayMode
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged

/** 应用入口：开启全面屏显示，并托管 Compose 界面。 */
class MainActivity : ComponentActivity() {
    private var calendarPermissionAnswer: kotlinx.coroutines.CompletableDeferred<Boolean>? = null
    private val calendarPermissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { result ->
        calendarPermissionAnswer?.complete(result[android.Manifest.permission.READ_CALENDAR] == true &&
            result[android.Manifest.permission.WRITE_CALENDAR] == true)
        calendarPermissionAnswer = null
    }

    override fun onDestroy() {
        calendarPermissionAnswer?.complete(false)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 系统已使用启动主题绘制 Logo，正文切回统一主题，不再继承启动图背景。
        setTheme(R.style.Theme_Bex)
        super.onCreate(savedInstanceState)
        GlobalLogging.initialize(applicationContext)
        (application as BexApplication).calendarApi.bindPermissionRequest(this) {
            if (calendarPermissionAnswer != null) false else {
                val answer = kotlinx.coroutines.CompletableDeferred<Boolean>()
                calendarPermissionAnswer = answer
                try {
                    calendarPermissionLauncher.launch(arrayOf(android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR))
                    answer.await()
                } finally { if (answer.isCompleted) calendarPermissionAnswer = null; answer.cancel() }
            }
        }
        enableEdgeToEdge()
        setContent {
            val runtime = (application as BexApplication).runtime
            val externalLinks = remember { ExternalLinkApi(this@MainActivity) }
            val displayMode = remember { DisplayModeApi(this@MainActivity) }
            val preferences by remember(runtime) {
                runtime.state.map { Triple(it.settings.language, it.settings.appearance, it.settings.themeMode) }.distinctUntilChanged()
            }.collectAsState(initial = runtime.state.value.settings.let { Triple(it.language, it.appearance, it.themeMode) })
            LaunchedEffect(preferences.third) { displayMode.apply(preferences.third) }
            BexDisplayMode(preferences.third, onDarkChanged = { dark ->
                // 系统栏图标跟随应用实际明暗，避免深色页面仍使用深色图标。
                val bars = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }) {
                BexLanguage(preferences.first) {
                    BexAppearance(preferences.second) {
                        BexTheme { com.agentlab.bex.layer02_ui.BexApp(runtime, onOpenSource = externalLinks::openProjectSource, onOpenWebPage = externalLinks::openWebPage) }
                    }
                }
            }
        }
    }
}
