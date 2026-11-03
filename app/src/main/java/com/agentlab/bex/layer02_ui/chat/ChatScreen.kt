package com.agentlab.bex.layer02_ui.chat

import android.content.Context
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.agentlab.bex.R
import com.agentlab.bex.layer05_common.model.ExecutionSnapshot
import com.agentlab.bex.layer05_common.model.TaskStatus
import com.agentlab.bex.layer05_common.model.ChatMessage
import com.agentlab.bex.layer05_common.model.ChatRole

/** ui 层只显示聊天记录，并把用户输入交给 execution 层。 */
class ChatScreen(
    private val context: Context,
    private val onSendMessage: (String) -> Unit,
) {
    private lateinit var messageColumn: LinearLayout
    private lateinit var messageScroll: ScrollView
    private lateinit var statusText: TextView

    fun createView(): View {
        val root = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
        }

        root.addView(TextView(context).apply {
            text = context.getString(R.string.chat_title)
            textSize = 22f
            setPadding(0, dp(8), 0, dp(12))
        })
        statusText = TextView(context).apply {
            textSize = 13f
            setPadding(0, 0, 0, dp(8))
        }
        root.addView(statusText)

        messageColumn = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
        }
        messageScroll = ScrollView(context).apply {
            isFillViewport = true
            addView(
                messageColumn,
                ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ),
            )
        }
        root.addView(
            messageScroll,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f,
            ),
        )

        val input = EditText(context).apply {
            hint = context.getString(R.string.chat_input_hint)
            setSingleLine(true)
            imeOptions = EditorInfo.IME_ACTION_SEND
        }
        val sendButton = Button(context).apply {
            text = context.getString(R.string.chat_send)
        }
        sendButton.setOnClickListener { send(input) }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                send(input)
                true
            } else {
                false
            }
        }

        root.addView(LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            addView(
                input,
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f),
            )
            addView(sendButton)
        })

        showMessages(emptyList())
        renderTaskStatus(null)
        return root
    }

    fun render(snapshot: ExecutionSnapshot) {
        renderTaskStatus(snapshot.latestTask?.status)
        showMessages(snapshot.messages)
    }

    private fun send(input: EditText) {
        val text = input.text.toString()
        if (text.isBlank()) return

        onSendMessage(text)
        input.text.clear()
        statusText.text = context.getString(R.string.execution_status_pending)
    }

    private fun renderTaskStatus(status: TaskStatus?) {
        val label = when (status) {
            null -> R.string.execution_status_idle
            TaskStatus.PENDING -> R.string.execution_status_pending
            TaskStatus.RUNNING -> R.string.execution_status_running
            TaskStatus.WAITING_FOR_USER -> R.string.execution_status_waiting_for_user
            TaskStatus.SUCCEEDED -> R.string.execution_status_succeeded
            TaskStatus.FAILED -> R.string.execution_status_failed
            TaskStatus.CANCELLED -> R.string.execution_status_cancelled
        }
        statusText.text = context.getString(label)
    }

    private fun showMessages(messages: List<ChatMessage>) {
        messageColumn.removeAllViews()

        if (messages.isEmpty()) {
            messageColumn.addView(TextView(context).apply {
                text = context.getString(R.string.chat_empty)
                textSize = 16f
                setPadding(0, dp(16), 0, dp(16))
            })
            return
        }

        messages.forEach { message ->
            val isUser = message.role == ChatRole.USER
            val bubble = TextView(context).apply {
                text = context.getString(
                    if (isUser) R.string.chat_user_message else R.string.chat_agent_message,
                    message.text,
                )
                textSize = 16f
                maxWidth = dp(320)
                setPadding(dp(12), dp(10), dp(12), dp(10))
                background = GradientDrawable().apply {
                    setColor(context.getColor(
                        if (isUser) R.color.chat_user_bubble else R.color.chat_agent_bubble,
                    ))
                    cornerRadius = dp(14).toFloat()
                }
            }
            messageColumn.addView(
                bubble,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                ).apply {
                    gravity = if (isUser) Gravity.END else Gravity.START
                    topMargin = dp(8)
                },
            )
        }

        messageScroll.post { messageScroll.fullScroll(View.FOCUS_DOWN) }
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt()
}
