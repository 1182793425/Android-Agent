package com.agentlab.bex.layer02_ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import com.agentlab.bex.R

/** 箭头和标题构成一个返回区域，不叠加通用按钮的左右内边距。 */
@Composable
fun BexSettingsHeader(title: String, onBack: () -> Unit) {
    val description = stringResource(R.string.back)
    val interaction = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().heightIn(min = BexStyle.header).padding(horizontal = BexStyle.lg),
        verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.heightIn(min = BexStyle.touch)
            .semantics { contentDescription = description }
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onBack),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(BexStyle.xs)) {
            BexIcon(R.drawable.ic_chevron_left, null)
            BexText(title, style = BexTheme.heading)
        }
    }
}
