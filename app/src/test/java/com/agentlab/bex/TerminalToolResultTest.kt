package com.agentlab.bex

import com.agentlab.bex.layer03_agent.AgentGateway
import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class TerminalToolResultTest {
    @Test fun explicitHandoverEndsTurnWithoutExtraModelOrRemainingActions() = runBlocking {
        var requests = 0
        var actions = 0
        val tool = object : FunctionCallTool {
            override val id = "handover"
            override val approvalRequired = false
            override fun executionDescriptor(call: ToolCall) = ToolExecutionDescriptor(ToolDisplayKind.OTHER)
            override fun discover(settings: AiSettings) = listOf(ToolDefinition(id, id, """{"type":"object"}"""))
            override suspend fun execute(call: ToolCall, context: ToolContext): String { actions++; return "{}" }
            override fun terminalMessage(call: ToolCall, result: String) = "User action needed; result unconfirmed."
        }
        val connection = object : AiConnection {
            override val protocol = ConversationProtocol.OPENAI_CHAT_COMPLETIONS
            override val supportsToolCalls = true
            override suspend fun inspect(profile: ModelProfile, action: InspectionAction, token: String) = ProfileInspection(token)
            override suspend fun complete(request: AiRequest): AiReply {
                requests++
                check(requests == 1) { "No extra model request after handover" }
                return AiReply("", "test", "test", listOf(ToolCall("one", "handover", "{}"), ToolCall("two", "handover", "{}")))
            }
        }
        val profile = ModelProfile(id = "test", model = "test", apiKey = "test")
        val reply = AgentGateway(listOf(connection), listOf(tool)).reply(
            listOf(ChatMessage(role = ChatRole.USER, text = "task")), AiSettings().selectProfile(listOf(profile), profile.id))
        assertEquals(1, requests)
        assertEquals(1, actions)
        assertEquals("User action needed; result unconfirmed.", reply.text)
        assertEquals(2, reply.toolExchanges.single().results.size)
        assertTrue(reply.toolExchanges.single().results.last().content.contains("TURN_ENDED_USER_TAKEOVER"))
    }
}
