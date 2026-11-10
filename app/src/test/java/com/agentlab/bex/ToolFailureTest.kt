package com.agentlab.bex

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ToolFailureTest {
    private val call = ToolCall("call", "sample", "{}")
    private open class SampleTool : FunctionCallTool {
        override val approvalRequired = false
        override val id = "sample"
        override fun discover(settings: AiSettings) = listOf(ToolDefinition("sample", "sample", """{"type":"object"}"""))
        override fun executionDescriptor(call: ToolCall) = ToolExecutionDescriptor(ToolDisplayKind.OTHER)
        override suspend fun execute(call: ToolCall, context: ToolContext) = "done"
    }

    @Test fun permissionReasonReturnsToModelWithoutConfiguredKey() = runBlocking {
        val profile = ModelProfile(id = "test", model = "test", apiKey = "private-api-key")
        val settings = AiSettings().selectProfile(listOf(profile), profile.id)
        val tool = object : SampleTool() {
            override suspend fun execute(call: ToolCall, context: ToolContext): String =
                throw SecurityException("Permission denied: private-api-key")
        }
        val result = JSONObject(ToolRegistry(listOf(tool), settings).execute(call))
        assertEquals("PERMISSION_DENIED", result.getString("error"))
        assertTrue(result.getBoolean("permission_denied"))
        assertTrue(result.getString("reason").contains("Permission denied"))
        assertFalse(result.toString().contains("private-api-key"))
    }

    @Test fun preparationFailuresAlsoReturnStrings() = runBlocking {
        val tools = listOf(object : SampleTool() {
            override fun executionDescriptor(call: ToolCall): ToolExecutionDescriptor = throw IllegalStateException("descriptor")
        }, object : SampleTool() {
            override fun cacheWithinTurn(operation: String): Boolean = throw AssertionError("cache policy")
        }, object : SampleTool() {
            override val cleanupTimeoutMillis: Long get() = throw IllegalStateException("cleanup configuration")
        })
        for (tool in tools) {
            val result = JSONObject(ToolRegistry(listOf(tool), AiSettings()).execute(call))
            assertTrue(result.getBoolean("failed"))
            assertTrue(result.has("reason"))
        }
    }

    @Test fun releaseFailureKeepsExecutedResult() = runBlocking {
        val tool = object : SampleTool() {
            override suspend fun release(call: ToolCall, context: ToolContext) { throw SecurityException("cannot close") }
        }
        val result = JSONObject(ToolRegistry(listOf(tool), AiSettings()).execute(call))
        assertEquals("TOOL_RELEASE_FAILED", result.getString("error"))
        assertEquals("done", result.getString("execution_result"))
        assertTrue(result.getString("cleanup_details").contains("cannot close"))
    }

    @Test fun failingResourceDoesNotSkipOtherResources() = runBlocking {
        var closed = false
        val tool = object : SampleTool() {
            override suspend fun execute(call: ToolCall, context: ToolContext): String {
                context.registerResource { closed = true }
                context.registerResource { throw AssertionError("close failed") }
                return "done"
            }
        }
        val result = JSONObject(ToolRegistry(listOf(tool), AiSettings()).execute(call))
        assertTrue(closed)
        assertEquals("done", result.getString("execution_result"))
        assertTrue(result.getString("cleanup_details").contains("close failed"))
    }

    @Test fun statusCallbackFailureDoesNotDiscardResult() = runBlocking {
        assertEquals("done", ToolRegistry(listOf(SampleTool()), AiSettings()) {
            throw IllegalStateException("UI callback")
        }.execute(call))
    }

    @Test fun timeoutReturnsErrorAndCancellationStillCleansUp() = runBlocking {
        var released = 0
        val entered = CompletableDeferred<Unit>()
        val tool = object : SampleTool() {
            override fun timeoutMillis(call: ToolCall) = if (call.id == "timeout") 1L else 30_000L
            override suspend fun execute(call: ToolCall, context: ToolContext): String {
                if (call.id != "timeout") entered.complete(Unit)
                awaitCancellation()
            }
            override suspend fun release(call: ToolCall, context: ToolContext) { released++ }
        }
        val registry = ToolRegistry(listOf(tool), AiSettings())
        assertEquals("TOOL_TIMEOUT", JSONObject(registry.execute(call.copy(id = "timeout"))).getString("error"))
        val task = launch { registry.execute(call) }
        withTimeout(5_000) { entered.await() }
        task.cancelAndJoin()
        assertTrue(task.isCancelled)
        assertEquals(2, released)
    }
    @Test fun uncertainActionsPreserveKnownResultAndPermissionCauseWithoutCredentials() = runBlocking {
        val profile = ModelProfile(id = "test", model = "test", apiKey = "private-api-key")
        val settings = AiSettings().selectProfile(listOf(profile), profile.id)
        val tool = object : SampleTool() {
            override suspend fun execute(call: ToolCall, context: ToolContext): String = throw OperationUncertainException("""{"accepted":true}""", SecurityException("INJECT_EVENTS permission denied private-api-key"))
        }
        val statuses = mutableListOf<ToolExecutionStatus>()
        val result = JSONObject(ToolRegistry(listOf(tool), settings, onStatus = { statuses.add(it) }).execute(call))
        assertTrue(result.getBoolean("operation_may_have_executed"))
        assertTrue(JSONObject(result.getString("execution_result")).getBoolean("accepted"))
        assertTrue(result.getBoolean("permission_denied"))
        assertTrue(result.getString("reason").contains("INJECT_EVENTS"))
        assertFalse(result.toString().contains("private-api-key"))
        assertEquals("OPERATION_UNCERTAIN", statuses.last().errorCode)
    }

}
