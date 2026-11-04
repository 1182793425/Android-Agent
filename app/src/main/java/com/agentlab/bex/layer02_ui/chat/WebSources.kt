package com.agentlab.bex.layer02_ui.chat

import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R
import com.agentlab.bex.layer02_ui.components.*
import com.agentlab.bex.layer06_common.model.WebEvidence

/** Only actual tool-returned URLs are listed; the menu uses the shared anchored dropdown. */
@Composable
internal fun WebSources(evidence: List<WebEvidence>, onOpenWebPage: (String) -> Boolean, active: Boolean) {
    val sources = remember(evidence) { evidence.filterNot { it.failed }.flatMap { it.sources }.distinctBy { it.url } }
    val choices = remember(sources) { sources.map { BexChoice(it.url, it.title) } }
    var failed by remember { mutableStateOf(false) }
    if (choices.isEmpty()) BexText(stringResource(R.string.web_no_sources), style = BexTheme.caption, color = BexTheme.colors.muted)
    else BexDropdown(stringResource(R.string.web_sources_count, choices.size), "", choices,
        onSelect = { failed = !onOpenWebPage(it) }, active = active)
    if (failed) BexText(stringResource(R.string.error_open_web_page), style = BexTheme.caption, color = BexTheme.colors.error)
}
