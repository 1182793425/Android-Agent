package com.agentlab.bex

import com.agentlab.bex.layer03_agent.AgentGateway
import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer03_agent.connections.streaming.ChatCompletionStream
import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ProtocolRecoveryTest {
    private val malformed = "<|DSML|function_calls>not a structured call"
    private val profile = ModelProfile(id = "test", model = "test", apiKey = "test")
    private val settings = AiSettings().selectProfile(listOf(profile), profile.id)

    @Test fun feedbackPreservesExecutedResultsAndImageWithoutRepeatingTool() = runBlocking {
        var actions = 0
        var requests = 0
        val tool = object : FunctionCallTool {
            override val id = "sample"
            override val approvalRequired = false
            override fun executionDescriptor(call: ToolCall) = ToolExecutionDescriptor(ToolDisplayKind.OTHER)
            override fun discover(settings: AiSettings) = listOf(ToolDefinition(id, id, """{"type":"object"}"""))
            override suspend fun execute(call: ToolCall, context: ToolContext): String {
                actions++
                context.recordVisionFrame(VisionFrame("image/jpeg", "YQ==", "sample"))
                return """{"accepted":true}"""
            }
        }
        val adapter = object : AiConnection {
            override val protocol = ConversationProtocol.OPENAI_CHAT_COMPLETIONS
            override val supportsToolCalls = true
            override suspend fun inspect(profile: ModelProfile, action: InspectionAction, token: String) = ProfileInspection(token)
            override suspend fun complete(request: AiRequest): AiReply {
                requests++
                return when (requests) {
                    1 -> AiReply("", "test", "test", listOf(ToolCall("already-executed", "sample", "{}")))
                    2 -> { assertEquals(1, request.frames.size); AiReply(malformed, "test", "test") }
                    3 -> {
                        assertEquals(1, actions)
                        assertEquals("already-executed", request.exchanges.single().calls.single().id)
                        assertEquals("YQ==", request.frames.single().base64)
                        assertTrue(request.messages.any { it.text.contains("previous_output") && it.text.contains(malformed) })
                        AiReply("Result remains unconfirmed.", "test", "test")
                    }
                    else -> error("Unexpected extra request")
                }
            }
        }
        val reply = AgentGateway(listOf(adapter), listOf(tool)).reply(listOf(ChatMessage(role = ChatRole.USER, text = "task")), settings)
        assertEquals("Result remains unconfirmed.", reply.text)
        assertEquals(1, actions)
        assertEquals(3, requests)
        assertEquals(1, reply.toolExchanges.size)
    }

    @Test fun repeatedBadFormatReturnsExplicitOutcomeWithBoundedRequests() = runBlocking {
        var requests = 0
        val adapter = object : AiConnection {
            override val protocol = ConversationProtocol.OPENAI_CHAT_COMPLETIONS
            override suspend fun inspect(profile: ModelProfile, action: InspectionAction, token: String) = ProfileInspection(token)
            override suspend fun complete(request: AiRequest): AiReply { requests++; return AiReply(malformed, "test", "test") }
        }
        val gateway = AgentGateway(listOf(adapter))
        gateway.protocolFallbackMessage = { "Unconfirmed: format correction failed." }
        val reply = gateway.reply(listOf(ChatMessage(role = ChatRole.USER, text = "hello")), settings)
        assertEquals(2, requests)
        assertEquals("Unconfirmed: format correction failed.", reply.text)
        assertTrue(reply.toolExchanges.isEmpty())
    }

    @Test fun streamKeepsMalformedTextForFeedbackWithoutPublishingIt() {
        val visible = mutableListOf<String>()
        val stream = ChatCompletionStream("test") { visible.add(it.text) }
        stream.accept(JSONObject().put("choices", org.json.JSONArray().put(JSONObject().put("index", 0)
            .put("delta", JSONObject().put("content", malformed)))).toString())
        stream.accept("""{"choices":[{"index":0,"delta":{},"finish_reason":"stop"}]}""")
        stream.accept("[DONE]")
        val text = stream.finish().getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content")
        assertEquals(malformed, text)
        assertTrue(visible.none { it.contains("DSML") })
        try { ProtocolTextGuard.validate(text); fail("Must request correction") }
        catch (e: AiException) { assertEquals(malformed, e.protocolText) }
    }
}
