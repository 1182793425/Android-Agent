package com.agentlab.bex

import com.agentlab.bex.layer03_agent.connections.streaming.*
import com.agentlab.bex.layer03_agent.protocol.AiException
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class StreamRequestDeadlineTest {
    @Test fun heartbeatsDoNotCountAsOutput() {
        assertFalse(StreamActivity.meaningful("""{"type":"ping"}""", ConversationProtocol.ANTHROPIC_MESSAGES))
        assertFalse(StreamActivity.meaningful("""{"choices":[{"delta":{"role":"assistant","content":""}}]}""", ConversationProtocol.OPENAI_CHAT_COMPLETIONS))
        assertTrue(StreamActivity.meaningful("""{"choices":[{"delta":{"content":"hello"}}]}""", ConversationProtocol.OPENAI_CHAT_COMPLETIONS))
        assertTrue(StreamActivity.meaningful("""{"choices":[{"delta":{"tool_calls":[{"index":0}]}}]}""", ConversationProtocol.OPENAI_CHAT_COMPLETIONS))
    }
    @Test fun noOutputTimesOutAndCancelsRequest() = runBlocking {
        var released = false
        try {
            StreamRequestDeadline.run(idleMillis = 30, totalMillis = 1000) { _ ->
                try { awaitCancellation() } finally { released = true }
            }
            fail("Must time out")
        } catch (e: AiException) {
            assertEquals(ChatFailure.RESPONSE_TIMEOUT, e.failure)
        }
        assertTrue(released)
    }
    @Test fun continuousActivityStillHasTotalDeadline() = runBlocking {
        try {
            StreamRequestDeadline.run(idleMillis = 1000, totalMillis = 30) { activity ->
                while (true) { activity(); delay(5) }
            }
            fail("Must time out")
        } catch (e: AiException) {
            assertEquals(ChatFailure.RESPONSE_TIMEOUT, e.failure)
        }
    }
    @Test fun externalCancellationRemainsCancellation() = runBlocking {
        try {
            withTimeout(30) {
                StreamRequestDeadline.run(idleMillis = 1000, totalMillis = 2000) { _ -> awaitCancellation() }
            }
            fail("Must cancel")
        } catch (_: TimeoutCancellationException) {}
    }
}
