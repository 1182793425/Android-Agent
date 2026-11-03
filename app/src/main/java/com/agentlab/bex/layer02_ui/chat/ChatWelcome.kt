package com.agentlab.bex.layer02_ui.chat

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.agentlab.bex.R

/** 欢迎内容使用稳定的窗口区域；键盘出现时只淡出提示卡，保留原位置。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ChatWelcome(onSuggestion: (String) -> Unit, modifier: Modifier = Modifier) {
    val keyboardVisible = WindowInsets.isImeVisible
    val suggestionsOpacity = animateFloatAsState(
        targetValue = if (keyboardVisible) 0f else 1f,
        animationSpec = tween(120),
        label = "提示卡透明度",
    )
    BoxWithConstraints(modifier = modifier) {
        val compact = maxHeight < 460.dp
        Box(
            modifier = Modifier.fillMaxSize().padding(bottom = if (compact) 100.dp else 160.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = stringResource(R.string.chat_welcome_title),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                if (!compact) {
                    Spacer(modifier = Modifier.height(28.dp))
                    Column(
                        modifier = Modifier
                            // 动画数值仅在图层中读取，不让淡出动画反复重组提示卡。
                            .graphicsLayer { alpha = suggestionsOpacity.value }
                            .then(if (keyboardVisible) Modifier.clearAndSetSemantics {} else Modifier),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        chatSuggestions.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { suggestion ->
                                    ChatSuggestionCard(
                                        suggestion = suggestion,
                                        enabled = !keyboardVisible,
                                        onSuggestion = onSuggestion,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatSuggestionCard(
    suggestion: ChatSuggestion,
    enabled: Boolean,
    onSuggestion: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val prompt = stringResource(suggestion.prompt)
    OutlinedCard(
        onClick = { onSuggestion(prompt) },
        enabled = enabled,
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.outlinedCardColors(containerColor = Color.Transparent),
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(suggestion.icon),
                contentDescription = null,
                modifier = Modifier.size(22.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(stringResource(suggestion.title), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** 提示卡只负责填入草稿，不执行工具或请求模型。 */
private data class ChatSuggestion(val title: Int, val prompt: Int, val icon: Int)

private val chatSuggestions = listOf(
    ChatSuggestion(R.string.chat_suggestion_explain, R.string.chat_prompt_explain, R.drawable.ic_lightbulb),
    ChatSuggestion(R.string.chat_suggestion_organize, R.string.chat_prompt_organize, R.drawable.ic_chat_bubble),
    ChatSuggestion(R.string.chat_suggestion_write, R.string.chat_prompt_write, R.drawable.ic_edit_note),
    ChatSuggestion(R.string.chat_suggestion_code, R.string.chat_prompt_code, R.drawable.ic_code),
)
