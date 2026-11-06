package com.agentlab.bex.layer03_agent.prompt

import com.agentlab.bex.layer06_common.model.ChatMessage
import com.agentlab.bex.layer06_common.model.ChatRole

/** 标题任务只读取首条问题，不携带凭据、工具定义或主对话的协议续接。 */
internal object ConversationTitlePrompt {
    fun messages(question: String) = listOf(
        ChatMessage(role = ChatRole.SYSTEM, text = "概括用户任务，生成简洁的对话标题，使用用户语言，最多20个汉字或8个英文单词。只返回标题，不回答问题，不调用工具。"),
        ChatMessage(role = ChatRole.USER, text = question.take(4000)),
    )
}
