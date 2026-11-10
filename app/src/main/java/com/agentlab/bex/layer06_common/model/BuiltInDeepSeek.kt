package com.agentlab.bex.layer06_common.model

/**
 * 内置 DeepSeek 凭据：调试期随首次启动写入用户设置，作为文本连接与网页搜索来源。
 *
 * 密钥随安装包分发，任何拿到 APK 的人都能取出；只用于开发调试，
 * 外发安装包前应改为用户自填或服务端代签。
 */
object BuiltInDeepSeek {
    const val API_KEY = "sk-8a187b5eb01547b180f1a8c00fcc75d8"
    const val BASE_URL = "https://api.deepseek.com"
    const val MODEL = "deepseek-chat"
    const val CONNECTION_ID = "builtin-deepseek"
    const val SEARCH_ID = "builtin-deepseek-search"

    fun connection(): ModelProfile = ModelProfile(
        id = CONNECTION_ID, name = "DeepSeek", providerId = "deepseek", baseUrl = BASE_URL,
        apiKey = API_KEY, model = MODEL, dialect = ReasoningDialect.DEEPSEEK,
        protocol = ConversationProtocol.OPENAI_CHAT_COMPLETIONS,
    )

    /** 与文本连接共用同一密钥；预置为可用，真实连通性以首次请求结果为准。 */
    fun searchSource(): WebSearchSource = WebSearchSource(
        id = SEARCH_ID, name = "DeepSeek 内置", baseUrl = BASE_URL, apiKey = API_KEY,
        timeoutMs = 60_000, tested = true, protocolId = "deepseek_search",
    )

    /**
     * 把内置连接与搜索来源并入用户配置：缺少就补齐，并让内置连接成为当前文本配置；
     * 网页搜索只补齐来源，用户已有选中的来源时保持不动。
     */
    fun seed(settings: AiSettings): AiSettings {
        val profiles = if (settings.profiles.any { it.id == CONNECTION_ID || it.apiKey == API_KEY }) settings.profiles
            else settings.profiles + connection()
        // 用户之前手工填过同一密钥时复用那条连接，避免出现两个相同的 DeepSeek 项。
        val target = profiles.firstOrNull { it.id == CONNECTION_ID } ?: profiles.firstOrNull { it.apiKey == API_KEY }
        var next = settings.copy(profiles = profiles).selectProfile(profiles, target?.id)
        val sources = if (next.webSearch.sources.any { it.id == SEARCH_ID || it.apiKey == API_KEY }) next.webSearch.sources
            else next.webSearch.sources + searchSource()
        val selected = next.webSearch.selectedId?.takeIf { id -> sources.any { it.id == id } } ?: SEARCH_ID
        return next.copy(
            webSearch = next.webSearch.copy(sources = sources, selectedId = selected),
            webSearchAndReadEnabled = next.webSearchAndReadEnabled || selected == SEARCH_ID,
        )
    }
}
