package com.agentlab.bex

import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer03_agent.connections.streaming.ChatCompletionStream
import com.agentlab.bex.layer06_common.model.ChatFailure
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ProtocolTextGuardTest {
    @Test fun privateMarkupIsRejectedAtEveryFragmentBoundary() {
        for (marker in listOf("<｜｜DSML｜｜", "<｜DSML｜", "<||DSML||", "<|DSML|")) {
            for (length in 1 until marker.indexOf("L") + 1) {
                assertEquals("answer\n", ProtocolTextGuard.visible("answer\n" + marker.take(length)))
            }
            try {
                ProtocolTextGuard.validate("answer\n$marker invoke name=\"android_shell\">")
                fail("私有标记不能成为正常回答")
            } catch (e: AiException) { assertEquals(ChatFailure.PROTOCOL_OUTPUT, e.failure) }
        }
    }

    @Test fun ordinaryCodeExamplesAndComparisonTextRemainVisible() {
        for (text in listOf("x < y", "`<｜｜DSML｜｜ invoke>`", "```xml\n<||DSML|| calls>\n```", "~~~xml\n<|DSML| calls>\n~~~")) {
            assertEquals(text, ProtocolTextGuard.visible(text, complete = true))
        }
    }

    @Test fun streamDoesNotPublishPrivateMarkupOrItsPrefix() {
        val snapshots = mutableListOf<AiProgress>()
        val stream = ChatCompletionStream("test") { snapshots.add(it) }
        fun delta(text: String) = JSONObject().put("choices", JSONArray().put(JSONObject()
            .put("index", 0).put("delta", JSONObject().put("content", text)))).toString()
        stream.accept(delta("<｜｜DS"))
        assertTrue(snapshots.all { it.text.isEmpty() && it.parts.isEmpty() })
        try {
            stream.accept(delta("ML｜｜ calls>"))
            stream.accept(JSONObject().put("choices", JSONArray().put(JSONObject()
                .put("finish_reason", "stop"))).toString())
            stream.accept("[DONE]")
            stream.finish()
            fail("完整响应也必须校验")
        } catch (e: AiException) { assertEquals(ChatFailure.PROTOCOL_OUTPUT, e.failure) }
        assertTrue(snapshots.all { !it.text.contains("DSML") })
    }

    @Test fun moreThanEightStructuredCallsAreAcceptedByStream() {
        val stream = ChatCompletionStream("test", null)
        val calls = JSONArray()
        repeat(16) { index -> calls.put(JSONObject().put("index", index).put("id", "call$index")
            .put("function", JSONObject().put("name", "sample").put("arguments", "{}"))) }
        stream.accept(JSONObject().put("choices", JSONArray().put(JSONObject().put("index", 0)
            .put("delta", JSONObject().put("tool_calls", calls)).put("finish_reason", "tool_calls"))).toString())
        stream.accept("[DONE]")
        assertEquals(16, stream.finish().getJSONArray("choices").getJSONObject(0)
            .getJSONObject("message").getJSONArray("tool_calls").length())
    }
}
