package com.agentlab.bex

import com.agentlab.bex.layer03_agent.connections.vision.VisionEncoding
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONArray
import org.junit.Assert.*
import org.junit.Test

class VisionEncodingTest {
    @Test
    fun imageBlocksFollowEachProtocolAndNeverPretendAPathIsAnImage() {
        val frame = VisionFrame("image/jpeg", "YQ==", "untrusted screen")
        ConversationProtocol.entries.forEach { protocol ->
            val target = JSONArray()
            VisionEncoding.append(target, listOf(frame), protocol)
            val message = target.getJSONObject(0)
            assertEquals("user", message.getString("role"))
            val image = message.getJSONArray("content").getJSONObject(1)
            when (protocol) {
                ConversationProtocol.OPENAI_CHAT_COMPLETIONS ->
                    assertEquals(
                        "data:image/jpeg;base64,YQ==",
                        image.getJSONObject("image_url").getString("url"),
                    )
                ConversationProtocol.OPENAI_RESPONSES -> {
                    assertEquals("input_image", image.getString("type"))
                    assertEquals("data:image/jpeg;base64,YQ==", image.getString("image_url"))
                }
                ConversationProtocol.ANTHROPIC_MESSAGES -> {
                    assertEquals("image", image.getString("type"))
                    assertEquals("YQ==", image.getJSONObject("source").getString("data"))
                }
            }
        }
    }

    @Test
    fun noImageDoesNotModifyTextRequests() {
        val target = JSONArray()
        VisionEncoding.append(target, emptyList(), ConversationProtocol.OPENAI_RESPONSES)
        assertEquals(0, target.length())
    }
}
