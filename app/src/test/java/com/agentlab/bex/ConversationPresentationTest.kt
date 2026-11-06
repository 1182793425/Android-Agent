package com.agentlab.bex

import com.agentlab.bex.layer06_common.markdown.MarkdownParser
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer03_agent.AgentGateway
import com.agentlab.bex.layer03_agent.protocol.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class ConversationPresentationTest {
    @Test fun finalMarkdownIncludesUnpublishedTailWithoutRestartingParser() {
        val parser = MarkdownParser()
        val partial = "第一段\n\n```kotlin\nval a = 1"
        val complete = partial + "\n```\n\n最后一段不会丢失"
        val streaming = parser.parse(partial, false)
        val finished = parser.parse(complete, true)
        assertNotEquals(complete, streaming.source)
        assertEquals(complete, finished.source)
        assertTrue(finished.renderBlocks.any { it.block.text.contains("最后一段不会丢失") })
        assertEquals(finished, MarkdownParser().parse(complete, true))
    }
    @Test fun copyingIncludesPublicTextButNotThinkingOrToolOutput() {
        val message = ChatMessage(role = ChatRole.ASSISTANT, text = "结果", trace = listOf(
            ConversationTraceNode("1", TraceKind.TEXT, "前文"),
            ConversationTraceNode("2", TraceKind.THINKING, "思考"),
            ConversationTraceNode("3", TraceKind.TOOL, "工具输出"),
            ConversationTraceNode("4", TraceKind.TEXT, "结果", finalAnswer = true)))
        assertEquals("前文\n\n结果", message.replyText())
        assertEquals("结果", message.copy(trace = emptyList()).replyText())
    }
    @Test fun titleUsesSelectedAdapterWithoutToolsOrConversationMutation() = runBlocking {
        var captured: AiRequest? = null
        val connection = object : AiConnection {
            override val protocol = ConversationProtocol.OPENAI_RESPONSES
            override suspend fun complete(request: AiRequest): AiReply {
                captured = request
                return AiReply("整理旅行计划", "custom", "model")
            }
            override suspend fun inspect(profile: ModelProfile, action: InspectionAction, token: String) = ProfileInspection(token)
        }
        val profile = ModelProfile(id = "test", model = "model", apiKey = "key", protocol = connection.protocol)
        val title = AgentGateway(listOf(connection)).title("帮我制定旅行计划", AiSettings().selectProfile(listOf(profile), profile.id))
        assertEquals("整理旅行计划", title)
        assertTrue(captured!!.tools.isEmpty())
        assertEquals("帮我制定旅行计划", captured!!.messages.last().text)
        assertEquals("model", captured!!.settings.model)
    }
    @Test fun diagnosticErrorsNeverIncludeExceptionMessageSecrets() {
        ExecutionLog.record("log-test", "turn-test", "model", "FAILED", IllegalStateException("private-api-key"))
        val entry = ExecutionLog.entries.value.last()
        assertEquals("log-test", entry.conversationId)
        assertTrue(entry.location.contains("IllegalStateException"))
        assertFalse(entry.location.contains("private-api-key"))
    }
}
