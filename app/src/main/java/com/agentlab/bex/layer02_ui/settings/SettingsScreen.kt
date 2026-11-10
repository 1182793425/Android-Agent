package com.agentlab.bex.layer02_ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer01_execution.ExecutionRuntime
import com.agentlab.bex.layer02_ui.chat.AgentRecordsPage
import com.agentlab.bex.layer02_ui.chat.approvalModeLabel
import com.agentlab.bex.layer02_ui.chat.confirmationIntent
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.*
import java.util.UUID

private enum class SettingsPage { HOME, CONNECTION, CAPABILITIES, WEB_SEARCH, SKILLS, APPROVAL, APPEARANCE, LANGUAGE, RECORDS, SCREEN }

/** 设置首页按用途分组，所有配置页都有一级入口，不再只藏在对话工具栏或能力页内。 */
@Composable
fun SettingsScreen(snapshot: ChatSnapshot, runtime: ExecutionRuntime, active: Boolean = true, onBack: () -> Unit,
    onOpenSource: () -> Boolean, preparePages: Boolean = true) {
    var childPage by rememberSaveable { mutableStateOf(SettingsPage.HOME) }
    var childVisible by rememberSaveable { mutableStateOf(false) }
    var childSettled by remember { mutableStateOf(false) }
    val homeScroll = rememberScrollState()
    val languageScroll = rememberScrollState()
    val approvalScroll = rememberScrollState()
    val webScroll = rememberLazyListState()
    var webSession by rememberSaveable { mutableStateOf(UUID.randomUUID().toString()) }
    var appearancePrepared by remember { mutableStateOf(false) }
    LaunchedEffect(preparePages) { if (preparePages) appearancePrepared = true }
    var sourceOpenFailed by remember { mutableStateOf(false) }
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    val version = remember(context) {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull().orEmpty()
    }
    val goTo: (SettingsPage) -> Unit = { page -> childPage = page; childVisible = true }
    val back = {
        focus.clearFocus(); keyboard?.hide()
        if (childPage != SettingsPage.HOME) { childSettled = false; childVisible = false } else onBack()
    }
    BackHandler(enabled = active, onBack = back)
    // 批准模式按会话保存；首页直接显示当前对话实际生效的取值。
    val scoped = snapshot.settings.forConversation(snapshot.active)
    val grants = snapshot.settings.approvalGrants[snapshot.activeId].orEmpty()
    Box(Modifier.fillMaxSize()) {
        // 首页与表单草稿由稳定的设置宿主持有，不随子页面反复创建。
        BexRetainedPage(childVisible && childSettled, Modifier.fillMaxSize().then(if (childPage != SettingsPage.HOME) Modifier.clearAndSetSemantics {} else Modifier)) {
            SettingsFrame(stringResource(R.string.settings_title), onBack, homeScroll) {
                SettingsGroup(stringResource(R.string.settings_models)) {
                    BexMenuItem(stringResource(R.string.connection_settings), { goTo(SettingsPage.CONNECTION) },
                        subtitle = stringResource(R.string.settings_models_subtitle))
                }
                SettingsGroup(stringResource(R.string.settings_approval)) {
                    BexMenuItem(stringResource(R.string.approval_title), { goTo(SettingsPage.APPROVAL) },
                        subtitle = stringResource(R.string.approval_current, stringResource(approvalModeLabel(scoped.approvalMode))))
                }
                SettingsGroup(stringResource(R.string.settings_capability)) {
                    BexMenuItem(stringResource(R.string.capability_management), { goTo(SettingsPage.CAPABILITIES) },
                        subtitle = stringResource(R.string.settings_capability_subtitle))
                    BexMenuItem(stringResource(R.string.web_search), {
                        webSession = UUID.randomUUID().toString(); goTo(SettingsPage.WEB_SEARCH)
                    }, subtitle = stringResource(if (snapshot.settings.webSearchAndReadEnabled) R.string.web_search_enabled else R.string.web_search_disabled))
                    BexMenuItem(stringResource(R.string.skill_management), { goTo(SettingsPage.SKILLS) },
                        subtitle = stringResource(R.string.skill_count, snapshot.settings.capabilities.count { it.type == CapabilityType.SKILL }))
                }
                SettingsGroup(stringResource(R.string.settings_general)) {
                    BexMenuItem(stringResource(R.string.appearance_settings), {
                        appearancePrepared = true; goTo(SettingsPage.APPEARANCE)
                    }, subtitle = stringResource(R.string.settings_appearance_subtitle))
                    BexMenuItem(stringResource(R.string.language_title), { goTo(SettingsPage.LANGUAGE) },
                        subtitle = stringResource(if (snapshot.settings.language == UiLanguage.CN) R.string.language_cn else R.string.language_en))
                }
                SettingsGroup(stringResource(R.string.settings_data)) {
                    BexMenuItem(stringResource(R.string.agent_records), { goTo(SettingsPage.RECORDS) },
                        subtitle = stringResource(R.string.settings_records_subtitle))
                    BexMenuItem(stringResource(R.string.screen_access_title), { goTo(SettingsPage.SCREEN) },
                        subtitle = stringResource(R.string.settings_screen_subtitle))
                }
                SettingsGroup(stringResource(R.string.settings_about)) {
                    BexMenuItem(stringResource(R.string.settings_version), {},
                        subtitle = if (version.isBlank()) stringResource(R.string.settings_version_unknown) else version,
                        enabled = false)
                    BexMenuItem(stringResource(R.string.source_code), {
                        sourceOpenFailed = !onOpenSource()
                    }, trailing = { BexIcon(R.drawable.ic_external_link, null) })
                }
                if (sourceOpenFailed) BexText(stringResource(R.string.error_open_source), color = BexTheme.colors.error)
            }
        }
        BexPageOverlay(visible = childVisible && childPage != SettingsPage.APPEARANCE, onBack = back, backEnabled = false,
            keepComposed = childSettled && childPage == SettingsPage.WEB_SEARCH,
            onClosed = { if (childPage != SettingsPage.APPEARANCE) { childPage = SettingsPage.HOME; childSettled = false } },
            onOpened = { childSettled = true }) {
            when (childPage) {
                SettingsPage.CONNECTION -> ModelManagementScreen(snapshot, runtime, back, active && childVisible, prepareEditor = childSettled)
                SettingsPage.CAPABILITIES -> CapabilityManagementScreen(snapshot, runtime, back, active && childVisible, childSettled)
                SettingsPage.WEB_SEARCH -> WebSearchSettingsPage(snapshot, runtime, webScroll, active && childVisible, webSession, back)
                SettingsPage.SKILLS -> SkillManagementScreen(snapshot, runtime, back, active && childVisible, childSettled)
                SettingsPage.APPROVAL -> ApprovalSettingsPage(snapshot, runtime, scoped, grants, approvalScroll, back)
                SettingsPage.RECORDS -> AgentRecordsPage(runtime, snapshot.activeId.orEmpty(), active && childVisible, back)
                SettingsPage.SCREEN -> ScreenSettingsScreen(snapshot, runtime, back, active && childVisible)
                SettingsPage.LANGUAGE -> SettingsFrame(stringResource(R.string.language_title), back, languageScroll) {
                    SettingsGroup(stringResource(R.string.language_title)) {
                        UiLanguage.entries.forEach { language ->
                            BexMenuItem(stringResource(if (language == UiLanguage.CN) R.string.language_cn else R.string.language_en),
                                { runtime.selectLanguage(language) }, selected = language == snapshot.settings.language,
                                enabled = !snapshot.savingSettings)
                        }
                    }
                }
                else -> Unit
            }
        }
        // 独立保留的页面，返回设置首页后仍保留草稿与列表位置。
        BexPageOverlay(visible = childVisible && childPage == SettingsPage.APPEARANCE, onBack = back, backEnabled = false,
            keepComposed = appearancePrepared, onOpened = { childSettled = true },
            onClosed = { if (childPage == SettingsPage.APPEARANCE && !childVisible) { childPage = SettingsPage.HOME; childSettled = false } }) {
            AppearanceSettings(snapshot, runtime, active = active && childVisible && childPage == SettingsPage.APPEARANCE, onBack = back)
        }
    }
}

/** 批准模式、审查连接与本对话已记住的自动批准集中在一页。 */
@Composable
private fun ApprovalSettingsPage(snapshot: ChatSnapshot, runtime: ExecutionRuntime, scoped: AiSettings,
    grants: List<String>, scroll: androidx.compose.foundation.ScrollState, onBack: () -> Unit) {
    SettingsFrame(stringResource(R.string.approval_title), onBack, scroll) {
        SettingsGroup(stringResource(R.string.approval_mode_group)) {
            ApprovalMode.entries.forEach { mode ->
                BexMenuItem(stringResource(approvalModeLabel(mode)), { runtime.setApprovalMode(mode) },
                    subtitle = stringResource(approvalModeHint(mode)), selected = scoped.approvalMode == mode,
                    enabled = !snapshot.savingSettings)
            }
        }
        if (scoped.approvalMode == ApprovalMode.REVIEW && snapshot.settings.profiles.isNotEmpty())
            SettingsGroup(stringResource(R.string.approval_reviewer)) {
            snapshot.settings.profiles.forEach { profile ->
                BexMenuItem(profile.connectionName(), { runtime.setApprovalReviewer(profile.id) },
                    subtitle = if (profile.model.isNotBlank()) profile.model else stringResource(R.string.approval_reviewer_label),
                    selected = scoped.approvalReviewerId == profile.id, enabled = !snapshot.savingSettings)
            }
        }
        SettingsGroup(stringResource(R.string.approval_grants_group)) {
            if (grants.isEmpty()) BexText(stringResource(R.string.approval_grants_empty),
                style = BexTheme.caption, color = BexTheme.colors.muted)
            else {
                grants.forEach { operation ->
                    BexText(confirmationIntent(operation), Modifier.padding(horizontal = BexStyle.md, vertical = BexStyle.xs),
                        style = BexTheme.caption, color = BexTheme.colors.muted)
                }
                BexMenuItem(stringResource(R.string.approval_grants_clear), { runtime.clearApprovalGrants() },
                    subtitle = stringResource(R.string.approval_grants_count, grants.size),
                    enabled = !snapshot.savingSettings)
            }
        }
        BexFormHint(stringResource(R.string.approval_settings_help))
    }
}

private fun approvalModeHint(mode: ApprovalMode): Int = when (mode) {
    ApprovalMode.ASK -> R.string.approval_ask_hint
    ApprovalMode.REVIEW -> R.string.approval_review_hint
    ApprovalMode.ALLOW -> R.string.approval_allow_hint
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
            verticalArrangement = Arrangement.spacedBy(BexStyle.sectionGap), content = content)
    }
}

/** 长表单复用相同页面结构，只测量和组合可见项。 */
@Composable
internal fun SettingsListFrame(title: String, onBack: () -> Unit, state: LazyListState, active: Boolean = true,
    footer: @Composable () -> Unit = {}, content: LazyListScope.() -> Unit) {
    SettingsScaffold(title, onBack, active, footer) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = state, contentPadding = PaddingValues(BexStyle.lg),
            verticalArrangement = Arrangement.spacedBy(BexStyle.sectionGap), content = content)
    }
}

@Composable
internal fun SettingsGroup(title: String? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(BexStyle.sectionGap)) {
        // 上方间距由页面容器提供，下方沿用同一档位；标题自身不再叠加纵向 padding。
        if (!title.isNullOrBlank()) BexFormLabel(title)
        BexPanel(Modifier.fillMaxWidth(), color = BexTheme.colors.panel, shape = BexShapes.panel,
            border = BorderStroke(BexStyle.border, BexTheme.colors.border)) {
            Column(Modifier.padding(BexStyle.activeInset), content = content)
        }
    }
}
