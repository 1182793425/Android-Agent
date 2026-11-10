package com.agentlab.bex.layer03_agent.protocol

import com.agentlab.bex.layer06_common.model.*
import java.net.URI

/** 所有对话协议共用的连接参数校验，不依据厂商品牌推断协议。 */
object ConnectionValidation {
    fun valid(profile: ModelProfile, requireModel: Boolean = true): Boolean = runCatching {
        val uri = URI(profile.baseUrl)
        ReasoningParameters.valid(profile) && uri.scheme == "https" && !uri.host.isNullOrBlank() && uri.userInfo == null && uri.query == null && uri.fragment == null &&
            profile.baseUrl.none { it.isISOControl() } && profile.apiKey.isNotBlank() && profile.apiKey.none { it.isISOControl() } &&
            (!requireModel || profile.model.isNotBlank()) && profile.providerId.isNotBlank() &&
            (profile.protocol != ConversationProtocol.ANTHROPIC_MESSAGES || profile.anthropicVersion.matches(Regex("\\d{4}-\\d{2}-\\d{2}")))
    }.getOrDefault(false)

    /** 同时接受协议根地址和完整生成端点，统一去掉生成路径后拼接目标路径。 */
    fun endpoint(profile: ModelProfile, path: String): String {
        var root = profile.baseUrl.trimEnd('/')
        for (suffix in listOf("/chat/completions", "/responses", "/messages")) {
            if (root.endsWith(suffix)) { root = root.removeSuffix(suffix); break }
        }
        return root + path
    }
}
