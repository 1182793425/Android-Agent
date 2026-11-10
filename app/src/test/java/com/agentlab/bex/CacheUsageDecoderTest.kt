package com.agentlab.bex

import com.agentlab.bex.layer03_agent.connections.CacheUsageDecoder
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer03_agent.connections.streaming.MessagesStream
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CacheUsageDecoderTest {
    @Test fun messagesStreamMergesUsageWithoutLosingCacheReadCounts() {
        val stream = MessagesStream(null)
        stream.accept("""{"type":"message_start","message":{"usage":{"input_tokens":10,"cache_read_input_tokens":70,"cache_creation_input_tokens":20}}}""")
        stream.accept("""{"type":"message_delta","delta":{"stop_reason":"end_turn"},"usage":{"output_tokens":1}}""")
        stream.accept("""{"type":"message_stop"}""")
        val usage = CacheUsageDecoder.read(stream.finish(), ConversationProtocol.ANTHROPIC_MESSAGES)
        assertEquals(100L, usage.inputTokens)
        assertEquals(70.0, usage.percent!!, 0.001)
    }
    @Test fun chatAndResponsesDecodeExplicitHits() {
        val deepseek = CacheUsageDecoder.read(JSONObject("""{"usage":{"prompt_tokens":100,"prompt_cache_hit_tokens":80}}"""), ConversationProtocol.OPENAI_CHAT_COMPLETIONS)
        val responses = CacheUsageDecoder.read(JSONObject("""{"usage":{"input_tokens":200,"input_tokens_details":{"cached_tokens":100}}}"""), ConversationProtocol.OPENAI_RESPONSES)
        assertEquals(60.0, (deepseek + responses).percent!!, 0.001)
    }
    @Test fun messagesIncludesReadAndWriteInInputButOnlyReadAsHits() {
        val usage = CacheUsageDecoder.read(JSONObject("""{"usage":{"input_tokens":20,"cache_read_input_tokens":60,"cache_creation_input_tokens":20}}"""), ConversationProtocol.ANTHROPIC_MESSAGES)
        assertEquals(100L, usage.inputTokens)
        assertEquals(60.0, usage.percent!!, 0.001)
    }
    @Test fun absentOrInvalidCountsAreNotZeroPercent() {
        for (json in listOf("{}", """{"usage":{"prompt_tokens":100}}""", """{"usage":{"prompt_tokens":10,"prompt_cache_hit_tokens":20}}""")) {
            val usage = CacheUsageDecoder.read(JSONObject(json), ConversationProtocol.OPENAI_CHAT_COMPLETIONS)
            assertNull(usage.percent)
            assertEquals(1, usage.missingRequests)
        }
        val zero = CacheUsageDecoder.read(JSONObject("""{"usage":{"prompt_tokens":100,"prompt_tokens_details":{"cached_tokens":0}}}"""), ConversationProtocol.OPENAI_CHAT_COMPLETIONS)
        assertEquals(0.0, zero.percent!!, 0.001)
    }
}
