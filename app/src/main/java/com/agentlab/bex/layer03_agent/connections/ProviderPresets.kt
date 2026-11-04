package com.agentlab.bex.layer03_agent.connections

import com.agentlab.bex.layer06_common.model.*

/** 只保存服务端公开配置，不包含密钥和易过时的默认模型 ID。模型由 /models 获取。 */
object ProviderPresets {
    val entries = listOf(
        ProviderPreset("deepseek", "DeepSeek", "https://api.deepseek.com", ReasoningDialect.DEEPSEEK),
        ProviderPreset("openai", "OpenAI", "https://api.openai.com/v1", ReasoningDialect.OPENAI),
        ProviderPreset("anthropic", "Anthropic", "https://api.anthropic.com/v1", ReasoningDialect.NONE,
            ConversationProtocol.ANTHROPIC_MESSAGES),
        ProviderPreset("qwen", "Qwen", "https://dashscope.aliyuncs.com/compatible-mode/v1", ReasoningDialect.QWEN),
        ProviderPreset("openrouter", "OpenRouter", "https://openrouter.ai/api/v1", ReasoningDialect.OPENROUTER),
    )
}
