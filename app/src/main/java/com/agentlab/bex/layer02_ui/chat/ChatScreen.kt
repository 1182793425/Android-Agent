package com.agentlab.bex.layer02_ui.chat

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.agentlab.bex.R

/** 对话页只组装界面；草稿内容在输入区内部读取，页面只响应已发送的消息。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen() {
    val messages = rememberSaveable { mutableStateOf(emptyList<String>()) }
    val inputState = rememberTextFieldState()
    val inputFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val onSend: (String) -> Unit = remember {
        { message: String -> messages.value = messages.value + message }
    }
    val onSuggestion: (String) -> Unit = remember(inputState, inputFocus, keyboard) {
        { prompt: String ->
            inputState.setTextAndPlaceCursorAtEnd(prompt)
            inputFocus.requestFocus()
            keyboard?.show()
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ),
        ) {
            TopAppBar(
                title = {
                    Text(stringResource(R.string.chat_title), style = MaterialTheme.typography.titleMedium)
                },
                actions = {
                    IconButton(onClick = {
                        messages.value = emptyList()
                        inputState.clearText()
                        focusManager.clearFocus()
                        keyboard?.hide()
                    }) {
                        Icon(
                            painterResource(R.drawable.ic_edit_square),
                            contentDescription = stringResource(R.string.chat_new_conversation),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent),
                windowInsets = WindowInsets(0, 0, 0, 0),
            )
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                if (messages.value.isEmpty()) {
                    // 欢迎内容与键盘避让区互为兄弟节点，不随输入区上浮反复居中。
                    ChatWelcome(onSuggestion, modifier = Modifier.matchParentSize())
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        // 在布局阶段合并系统导航栏和键盘边距，不额外启动一套高度动画。
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime)),
                ) {
                    if (messages.value.isEmpty()) {
                        Spacer(modifier = Modifier.weight(1f))
                    } else {
                        ChatMessages(
                            messages = messages.value,
                            modifier = Modifier
                                .weight(1f)
                                .align(Alignment.CenterHorizontally)
                                .widthIn(max = 840.dp)
                                .fillMaxWidth(),
                        )
                    }
                    ChatInput(
                        inputState = inputState,
                        focusRequester = inputFocus,
                        onSend = onSend,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .widthIn(max = 840.dp)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }
    }
}

/** 消息列表只接收发送后的内容，不订阅草稿、光标或输入焦点。 */
@Composable
private fun ChatMessages(messages: List<String>, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size) {
        if (messages.isNotEmpty()) {
            // 只在新增消息时定位，避免滚动动画与系统键盘动画互相争抢。
            listState.scrollToItem(messages.lastIndex)
        }
    }
    LazyColumn(
        state = listState,
        modifier = modifier,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(
            items = messages,
            key = { index, _ -> index },
            contentType = { _, _ -> "user_message" },
        ) { _, message ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 40.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                ) {
                    SelectionContainer {
                        Text(
                            text = message,
                            modifier = Modifier
                                .widthIn(max = 560.dp)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        }
    }
}
