package com.agentlab.bex.layer01_execution

import android.os.Bundle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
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
    private var directoryConversation: String? = null
    private val directoryPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocumentTree()) { uri ->
        val id = directoryConversation; directoryConversation = null
        if (uri != null && id != null) lifecycleScope.launch {
            try { val app = application as BexApplication; app.documentTree.grant(id, uri); app.runtime.attachDocument(id, uri.toString()) }
            catch(e: kotlinx.coroutines.CancellationException) { throw e } catch(e: Exception) { ExecutionLogAttachmentFailure(e) }
        }
    }
    private var voiceConversation: String? = null
    private val voiceInput = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { result ->
        val id = voiceConversation; voiceConversation = null
        val text = result.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()
        if (result.resultCode == RESULT_OK && id != null && !text.isNullOrBlank()) lifecycleScope.launch {
            try { val app = application as BexApplication; val path = "imports/voice-" + java.util.UUID.randomUUID().toString() + ".txt"
                app.documents.write(id, path, text.take(60_000)); app.runtime.attachDocument(id, path)
            } catch(e: kotlinx.coroutines.CancellationException) { throw e } catch(e: Exception) { ExecutionLogAttachmentFailure(e) }
        }
    }
    override fun onNewIntent(intent: android.content.Intent) { super.onNewIntent(intent); setIntent(intent); receiveShare(intent) }
    private fun receiveShare(incoming: android.content.Intent) {
        if (incoming.action !in setOf(android.content.Intent.ACTION_SEND, android.content.Intent.ACTION_SEND_MULTIPLE)) return
        lifecycleScope.launch {
            val app = application as BexApplication
            app.runtime.state.first { it.ready }
            val id = app.runtime.state.value.activeId ?: return@launch
            try {
                val text = incoming.getStringExtra(android.content.Intent.EXTRA_TEXT)
                if (!text.isNullOrBlank()) {
                    val path = "imports/shared-" + java.util.UUID.randomUUID().toString() + ".txt"
                    app.documents.write(id, path, text.take(100_000)); app.runtime.attachDocument(id, path)
                }
                @Suppress("DEPRECATION")
                val uris = if (incoming.action == android.content.Intent.ACTION_SEND_MULTIPLE)
                    incoming.getParcelableArrayListExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM).orEmpty()
                    else listOfNotNull(incoming.getParcelableExtra<android.net.Uri>(android.content.Intent.EXTRA_STREAM))
                uris.take(10).forEach { app.runtime.attachDocument(id, app.documents.import(id, it)) }
            } catch(e: kotlinx.coroutines.CancellationException) { throw e } catch(e: Exception) { ExecutionLogAttachmentFailure(e) }
        }
    }
    private var locationPermissionAnswer: kotlinx.coroutines.CompletableDeferred<Boolean>? = null
    private val locationPermissionLauncher = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { result ->
        locationPermissionAnswer?.complete(result[android.Manifest.permission.ACCESS_COARSE_LOCATION] == true)
        locationPermissionAnswer = null
    }
    private var notificationPermissionAnswer: kotlinx.coroutines.CompletableDeferred<Boolean>? = null
    private val notificationPermissionLauncher = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        notificationPermissionAnswer?.complete(it); notificationPermissionAnswer = null
    }
    private var attachmentConversation: String? = null
    private val attachmentPicker = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri ->
        val id = attachmentConversation
        attachmentConversation = null
        if (uri != null && id != null) lifecycleScope.launch {
            try {
                val app = application as BexApplication
                val path = app.documents.import(id, uri)
                app.runtime.attachDocument(id, path)
            } catch (e: kotlinx.coroutines.CancellationException) { throw e
            } catch (e: Exception) { ExecutionLogAttachmentFailure(e) }
        }
    }
    private fun ExecutionLogAttachmentFailure(e: Exception) {
        com.agentlab.bex.layer06_common.model.ExecutionLog.record(stage = "attachment-import", outcome = "FAILED", error = e)
        android.widget.Toast.makeText(this, com.agentlab.bex.R.string.attachment_failed, android.widget.Toast.LENGTH_LONG).show()
    }
    private var calendarPermissionAnswer: kotlinx.coroutines.CompletableDeferred<Boolean>? = null
    private val calendarPermissionLauncher = registerForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) { result ->
        calendarPermissionAnswer?.complete(result[android.Manifest.permission.READ_CALENDAR] == true &&
            result[android.Manifest.permission.WRITE_CALENDAR] == true)
        calendarPermissionAnswer = null
    }

    override fun onDestroy() {
        locationPermissionAnswer?.complete(false)
        (application as BexApplication).locationApi.unbind(this)
        notificationPermissionAnswer?.complete(false)
        calendarPermissionAnswer?.complete(false)
        super.onDestroy()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // 系统已使用启动主题绘制 Logo，正文切回统一主题，不再继承启动图背景。
        setTheme(R.style.Theme_Bex)
        super.onCreate(savedInstanceState)
        GlobalLogging.initialize(applicationContext)
        (application as BexApplication).locationApi.bind(this) {
            if (locationPermissionAnswer != null) false else {
                val answer = kotlinx.coroutines.CompletableDeferred<Boolean>()
                locationPermissionAnswer = answer
                try { locationPermissionLauncher.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.ACCESS_COARSE_LOCATION)); answer.await() }
                finally { if (locationPermissionAnswer === answer) locationPermissionAnswer = null; answer.cancel() }
            }
        }
        (application as BexApplication).fileShare.bind(this)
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
        (application as BexApplication).notifications.bind(this) {
            if (notificationPermissionAnswer != null) false else {
                val answer = kotlinx.coroutines.CompletableDeferred<Boolean>(); notificationPermissionAnswer = answer
                try { notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS); answer.await() }
                finally { if (answer.isCompleted) notificationPermissionAnswer = null; answer.cancel() }
            }
        }
        receiveShare(intent)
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
                        BexTheme { com.agentlab.bex.layer02_ui.BexApp(runtime, onOpenSource = externalLinks::openProjectSource, onOpenWebPage = externalLinks::openWebPage, onPickFile = { attachmentConversation = runtime.state.value.activeId; attachmentPicker.launch(arrayOf("*/*")) }, onPickFolder = { directoryConversation = runtime.state.value.activeId; directoryPicker.launch(null) }, onVoiceInput = {
                            voiceConversation = runtime.state.value.activeId
                            try { voiceInput.launch(android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)) }
                            catch(e: Exception) { ExecutionLogAttachmentFailure(e) }
                        }) }
                    }
                }
            }
        }
    }
}
