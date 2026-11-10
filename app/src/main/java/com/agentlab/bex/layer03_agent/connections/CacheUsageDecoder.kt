package com.agentlab.bex.layer03_agent.connections

import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 按协议解码输入及缓存读取Token；缓存写入不计为命中。 */
internal object CacheUsageDecoder {
    fun read(json: JSONObject, protocol: ConversationProtocol): CacheUsage {
        val usage = json.optJSONObject("usage") ?: return CacheUsage(missingRequests = 1)
        fun count(obj: JSONObject?, key: String): Long? =
            (obj?.opt(key) as? Number)?.let {
                val value = it.toLong()
                value.takeIf { value in 0..1_000_000_000_000L && it.toDouble() == value.toDouble() }
            }
        val input: Long?
        val cached: Long?
        when (protocol) {
            ConversationProtocol.OPENAI_CHAT_COMPLETIONS -> {
                input = count(usage, "prompt_tokens")
                cached = count(usage, "prompt_cache_hit_tokens")
                    ?: count(usage.optJSONObject("prompt_tokens_details"), "cached_tokens")
            }
            ConversationProtocol.OPENAI_RESPONSES -> {
                input = count(usage, "input_tokens")
                cached = count(usage.optJSONObject("input_tokens_details"), "cached_tokens")
            }
            ConversationProtocol.ANTHROPIC_MESSAGES -> {
                cached = count(usage, "cache_read_input_tokens")
                input = count(usage, "input_tokens")?.let {
                    it + (cached ?: 0) + (count(usage, "cache_creation_input_tokens") ?: 0)
                }
            }
        }
        return if (input != null && cached != null && cached <= input)
            CacheUsage(input, cached, reportedRequests = 1) else CacheUsage(missingRequests = 1)
    }
}
