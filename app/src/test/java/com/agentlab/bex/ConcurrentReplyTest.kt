package com.agentlab.bex

import com.agentlab.bex.layer03_agent.AgentGateway
import com.agentlab.bex.layer03_agent.protocol.*
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test

class ConcurrentReplyTest {
    @Test fun cancellingOneReplyDoesNotBlockOrCancelAnother() = runBlocking {
        val entered = CompletableDeferred<Unit>()
        val adapter = object : AiConnection {
            override val protocol = ConversationProtocol.OPENAI_CHAT_COMPLETIONS
            override val displayName = "test"
            override val supportsToolCalls = true
            override suspend fun complete(request: AiRequest): AiReply {
                if (request.settings.model == "slow") { entered.complete(Unit); awaitCancellation() }
                return AiReply("second answer", "test", request.settings.model)
            }
            override suspend fun inspect(profile: ModelProfile, action: InspectionAction, token: String) = ProfileInspection(token)
        }
        val gateway = AgentGateway(listOf(adapter))
        fun settings(model: String): AiSettings {
            val profile = ModelProfile(id = model, model = model, apiKey = "test")
            return AiSettings().selectProfile(listOf(profile), profile.id)
        }
        val history = listOf(ChatMessage(role = ChatRole.USER, text = "hello"))
        val first = async { gateway.reply(history, settings("slow"), conversationId = "a") }
        withTimeout(5000) { entered.await() }
        val second = async { gateway.reply(history, settings("fast"), conversationId = "b") }
        assertEquals("second answer", withTimeout(5000) { second.await() }.text)
        first.cancelAndJoin()
        assertTrue(first.isCancelled)
        assertFalse(second.isCancelled)
    }
}
