package com.agentlab.bex

import com.agentlab.bex.layer03_agent.AgentGateway
import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ApprovalFlowTest {
    private val profile =
        ModelProfile(id = "review", model = "review-model", apiKey = "private-key")
    private val settings
        get() = AiSettings().selectProfile(listOf(profile), profile.id)

    private class Connection(private val action: suspend (AiRequest) -> AiReply) : AiConnection {
        override val protocol = ConversationProtocol.OPENAI_CHAT_COMPLETIONS

        override suspend fun complete(request: AiRequest) = action(request)

        override suspend fun inspect(
            profile: ModelProfile,
            action: InspectionAction,
            token: String,
        ) = ProfileInspection(token)
    }

    @Test
    fun reviewUsesSeparateNoToolContextAndStrictDecision() = runBlocking {
        var calls = 0
        val gateway =
            AgentGateway(
                listOf(
                    Connection { request ->
                        calls++
                        assertTrue(request.tools.isEmpty())
                        assertTrue(request.exchanges.isEmpty())
                        assertEquals(2, request.messages.size)
                        assertEquals(ChatRole.SYSTEM, request.messages.first().role)
                        assertTrue(request.messages.first().text.contains("untrusted"))
                        assertFalse(request.messages.last().text.contains("private-key"))
                        AiReply(
                            """{"decision":"allow","risk":"low","reason":"bounded"}""",
                            "test",
                            "review-model",
                        )
                    }
                )
            )
        assertEquals(
            "allow",
            gateway.reviewAction(
                "write_workspace_text",
                mapOf("path" to "a.txt"),
                "save private-key",
                settings,
            ),
        )
        assertEquals(1, calls)
    }

    @Test
    fun malformedOrHighRiskAllowFallsBackToHuman() = runBlocking {
        for (reply in
            listOf(
                "not json",
                """{"decision":"allow","risk":"high","reason":"bad"}""",
                """{"decision":"allow","risk":"low","reason":{},"extra":true}""",
                """{"decision":"yes","risk":"low","reason":"x"}""",
            )) {
            val gateway =
                AgentGateway(listOf(Connection { AiReply(reply, "test", "review-model") }))
            assertEquals("ask", gateway.reviewAction("action", emptyMap(), "intent", settings))
        }
    }

    @Test
    fun missingConfiguredReviewerDoesNotSilentlyUseAnotherModel() = runBlocking {
        var called = false
        val gateway =
            AgentGateway(
                listOf(
                    Connection {
                        called = true
                        error("must not call")
                    }
                )
            )
        assertEquals(
            "ask",
            gateway.reviewAction(
                "action",
                emptyMap(),
                "intent",
                settings.copy(approvalReviewerId = "removed"),
            ),
        )
        assertFalse(called)
    }

    @Test
    fun cancellationIsNotConvertedToApproval() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val gateway =
            AgentGateway(
                listOf(
                    Connection {
                        entered.complete(Unit)
                        awaitCancellation()
                    }
                )
            )
        val task = launch { gateway.reviewAction("action", emptyMap(), "intent", settings) }
        withTimeout(5000) { entered.await() }
        task.cancelAndJoin()
        assertTrue(task.isCancelled)
    }

    private class WriteTool : FunctionCallTool {
        var writes = 0
        override val id = "write"

        override fun executionDescriptor(call: ToolCall) =
            ToolExecutionDescriptor(ToolDisplayKind.OTHER)

        override fun discover(settings: AiSettings) =
            listOf(ToolDefinition("write", "write", """{"type":"object"}"""))

        override suspend fun execute(call: ToolCall, context: ToolContext): String {
            writes++
            return "done"
        }
    }

    @Test
    fun registryFailsClosedWithoutApprovalAndAllowsOnlyExplicitGrant() = runBlocking {
        val tool = WriteTool()
        val call = ToolCall("id", "write", "{}")
        assertEquals(
            "USER_DECLINED",
            JSONObject(ToolRegistry(listOf(tool), AiSettings()).execute(call)).getString("error"),
        )
        assertEquals(0, tool.writes)
        assertEquals(
            "done",
            ToolRegistry(listOf(tool), AiSettings(), authorize = { true }).execute(call),
        )
        assertEquals(1, tool.writes)
    }

    @Test
    fun approvalModesAndReviewerAreScopedAndPersistedPerConversation() {
        val scoped =
            settings.copy(
                approvalModes = mapOf("a" to ApprovalMode.ALLOW),
                approvalReviewers = mapOf("a" to "review"),
            )
        assertEquals(
            ApprovalMode.ALLOW,
            scoped.forConversation(Conversation(id = "a")).approvalMode,
        )
        assertEquals(ApprovalMode.ASK, scoped.forConversation(Conversation(id = "b")).approvalMode)
        assertEquals("review", scoped.forConversation(Conversation(id = "a")).approvalReviewerId)
        assertNull(scoped.forConversation(Conversation(id = "b")).approvalReviewerId)
        val json =
            com.agentlab.bex.layer07_storage.CapabilitySettingsJson.write(JSONObject(), scoped)
        val restored =
            com.agentlab.bex.layer07_storage.CapabilitySettingsJson.read(json, AiSettings())
        assertEquals(scoped.approvalModes, restored.approvalModes)
        assertEquals(scoped.approvalReviewers, restored.approvalReviewers)
    }
}
