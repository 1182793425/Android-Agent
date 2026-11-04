package com.agentlab.bex.layer02_ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer02_ui.failureText
import com.agentlab.bex.layer01_execution.ExecutionRuntime
import com.agentlab.bex.layer05_common.model.*

private enum class SettingsPage { HOME, LANGUAGE, CONNECTION, APPEARANCE }

/** 通用设置导航；模型适配器信息来自执行层，不硬编码厂商页面。 */
@Composable
fun SettingsScreen(snapshot: ChatSnapshot, runtime: ExecutionRuntime, active: Boolean = true, onBack: () -> Unit,
    onOpenSource: () -> Boolean, preparePages: Boolean = true) {
    var childPage by rememberSaveable { mutableStateOf(SettingsPage.HOME) }
    var childVisible by rememberSaveable { mutableStateOf(false) }
    var childSettled by remember { mutableStateOf(false) }
    val homeScroll = rememberScrollState()
    val languageScroll = rememberScrollState()
    var appearancePrepared by remember { mutableStateOf(false) }
    LaunchedEffect(preparePages) { if (preparePages) appearancePrepared = true }
    var sourceOpenFailed by remember { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val back = {
        focus.clearFocus(); keyboard?.hide()
        if (childPage != SettingsPage.HOME) { childSettled = false; childVisible = false } else onBack()
    }
    BackHandler(enabled = active, onBack = back)
    Box(Modifier.fillMaxSize()) {
        // 首页与表单草稿由稳定的设置宿主持有，不随子页面反复创建。
        BexRetainedPage(childVisible && childSettled, Modifier.fillMaxSize().then(if (childPage != SettingsPage.HOME) Modifier.clearAndSetSemantics {} else Modifier)) {
            SettingsFrame(stringResource(R.string.settings_title), onBack, homeScroll) {
                SettingsGroup(stringResource(R.string.settings_models)) {
                    BexMenuItem(stringResource(R.string.connection_settings), {
                        childPage = SettingsPage.CONNECTION; childVisible = true
                    })
                    BexToggleRow(stringResource(R.string.web_search_and_read), snapshot.settings.webSearchAndReadEnabled,
                        runtime::setWebSearchAndRead, enabled = active && !snapshot.savingSettings)
                }
                SettingsGroup(stringResource(R.string.settings_general)) {
                    BexMenuItem(stringResource(R.string.appearance_settings), {
                        appearancePrepared = true; childPage = SettingsPage.APPEARANCE; childVisible = true
                    })
                    BexMenuItem(stringResource(R.string.language_title), {
                        childPage = SettingsPage.LANGUAGE; childVisible = true
                    })
                }
                SettingsGroup(stringResource(R.string.settings_about)) {
                    BexMenuItem(stringResource(R.string.source_code), {
                        sourceOpenFailed = !onOpenSource()
                    }, trailing = { BexIcon(R.drawable.ic_external_link, null) })
                }
                if (sourceOpenFailed) BexText(stringResource(R.string.error_open_source), color = BexTheme.colors.error)
            }
        }
        BexPageOverlay(visible = childVisible && childPage != SettingsPage.APPEARANCE, onBack = back, backEnabled = false,
            onClosed = { if (childPage != SettingsPage.APPEARANCE) { childPage = SettingsPage.HOME; childSettled = false } },
            onOpened = { childSettled = true }) {
            if (childPage == SettingsPage.CONNECTION) {
                ModelManagementScreen(snapshot, runtime, back, active && childVisible, prepareEditor = childSettled)
            } else SettingsFrame(stringResource(R.string.language_title), back, languageScroll) {
                if (childPage == SettingsPage.LANGUAGE) SettingsGroup(stringResource(R.string.language_title)) {
                    UiLanguage.entries.forEach { language ->
                        BexMenuItem(stringResource(if (language == UiLanguage.CN) R.string.language_cn else R.string.language_en),
                            { runtime.selectLanguage(language) }, selected = language == snapshot.settings.language,
                            enabled = !snapshot.savingSettings)
                    }
                }
            }
        }
        // Independent retained page: drafts and list positions survive returning to the settings home.
        BexPageOverlay(visible = childVisible && childPage == SettingsPage.APPEARANCE, onBack = back, backEnabled = false,
            keepComposed = appearancePrepared, onOpened = { childSettled = true },
            onClosed = { if (childPage == SettingsPage.APPEARANCE && !childVisible) { childPage = SettingsPage.HOME; childSettled = false } }) {
            AppearanceSettings(snapshot, runtime, active = active && childVisible && childPage == SettingsPage.APPEARANCE, onBack = back)
        }
    }
}

@Composable
private fun SettingsScaffold(title: String, onBack: () -> Unit, active: Boolean = true, footer: @Composable () -> Unit,
    body: @Composable ColumnScope.() -> Unit) {
    BexPanel(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().then(if (active) Modifier.imePadding() else Modifier)) {
            BexSettingsHeader(title, onBack)
            body()
            footer()
        }
    }
}

@Composable
internal fun SettingsFrame(title: String, onBack: () -> Unit, scroll: androidx.compose.foundation.ScrollState,
    footer: @Composable () -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    SettingsScaffold(title, onBack, footer = footer) {
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll).padding(BexStyle.lg),
            verticalArrangement = Arrangement.spacedBy(BexStyle.lg), content = content)
    }
}

/** Long forms use the same page structure, with only visible rows measured and composed. */
@Composable
internal fun SettingsListFrame(title: String, onBack: () -> Unit, state: LazyListState, active: Boolean = true,
    footer: @Composable () -> Unit = {}, content: LazyListScope.() -> Unit) {
    SettingsScaffold(title, onBack, active, footer) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state, contentPadding = PaddingValues(BexStyle.lg),
            verticalArrangement = Arrangement.spacedBy(BexStyle.lg), content = content)
    }
}

@Composable
internal fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BexStyle.xs)) {
        // 分组标题属于外层，不能被包进选项卡片的圆角与边框。
        BexMenuHeading(title)
        BexPanel(Modifier.fillMaxWidth(), color = BexTheme.colors.panel, shape = BexShapes.panel,
            border = BorderStroke(BexStyle.border, BexTheme.colors.border)) {
            Column(Modifier.padding(BexStyle.activeInset), content = content)
        }
    }
}
