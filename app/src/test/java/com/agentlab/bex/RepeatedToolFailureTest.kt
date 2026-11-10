package com.agentlab.bex

import com.agentlab.bex.layer03_agent.AgentGateway
import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.*
import org.junit.Test

class RepeatedToolFailureTest {
    @Test
    fun stopsActionsAfterTwoConsecutiveFailuresAndRequestsAnExplanation() = runBlocking {
        var executed = 0
        val tool =
            object : FunctionCallTool {
                override val approvalRequired = false
                override val id = "sample"

                override fun executionDescriptor(call: ToolCall) =
                    ToolExecutionDescriptor(ToolDisplayKind.OTHER)

                override fun discover(settings: AiSettings) =
                    listOf(ToolDefinition("sample", "sample", """{"type":"object"}"""))

                override suspend fun execute(call: ToolCall, context: ToolContext): String {
                    executed++
                    throw SecurityException("permission denied")
                }
            }
        val adapter =
            object : AiConnection {
                override val protocol = ConversationProtocol.OPENAI_CHAT_COMPLETIONS
                override val supportsToolCalls = true

                override suspend fun inspect(
                    profile: ModelProfile,
                    action: InspectionAction,
                    token: String,
                ) = ProfileInspection(token)

                override suspend fun complete(request: AiRequest): AiReply {
                    if (request.tools.isEmpty()) {
                        assertEquals(2, executed)
                        return AiReply("Permission denied; action stopped", "test", "test")
                    }
                    assertEquals(1, request.tools.size)
                    if (request.exchanges.isNotEmpty())
                        assertTrue(
                            request.exchanges
                                .first()
                                .results
                                .first()
                                .content
                                .contains("PERMISSION_DENIED")
                        )
                    val round = request.exchanges.size
                    return if (round < 15)
                        AiReply("", "test", "test", listOf(ToolCall("call$round", "sample", "{}")))
                    else AiReply("complete", "test", "test")
                }
            }
        val profile = ModelProfile(id = "test", model = "test", apiKey = "test")
        val result =
            withTimeout(5_000) {
                AgentGateway(listOf(adapter), listOf(tool))
                    .reply(
                        listOf(ChatMessage(role = ChatRole.USER, text = "task")),
                        AiSettings().selectProfile(listOf(profile), profile.id),
                    )
            }
        assertEquals(2, executed)
        assertEquals(2, result.toolExchanges.size)
        assertEquals("Permission denied; action stopped", result.text)
    }
}
