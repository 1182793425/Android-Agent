package com.agentlab.bex

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.capabilities.context.ReadArchivedToolResult
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class ContextProjectionTest {
    @Test
    fun outdatedViewsAreVisibleSummariesWhileCanonicalHistoryAndRecallRemainComplete() =
        runBlocking {
            val source =
                object : FunctionCallTool {
                    override val id = "snapshot"
                    override val approvalRequired = false

                    override fun discover(settings: AiSettings) =
                        listOf(ToolDefinition(id, "test", """{"type":"object"}"""))

                    override fun executionDescriptor(call: ToolCall) =
                        ToolExecutionDescriptor(ToolDisplayKind.OTHER)

                    override suspend fun execute(call: ToolCall, context: ToolContext): String {
                        val reference = JSONObject(call.arguments).getString("reference")
                        context.recordContextProjection(
                            ContextProjection(
                                reference,
                                "state",
                                JSONObject()
                                    .put("reference", reference)
                                    .put("archived", true)
                                    .toString(),
                            )
                        )
                        return JSONObject()
                            .put("payload", "sensitive-existing-value-" + reference)
                            .toString()
                    }
                }
            val reader = ReadArchivedToolResult()
            val registry = ToolRegistry(listOf(source, reader), AiSettings())
            val first = ToolCall("a", "snapshot", """{"reference":"state-a"}""")
            val second = ToolCall("b", "snapshot", """{"reference":"state-b"}""")
            val rawA = registry.execute(first)
            val rawB = registry.execute(second)
            val canonical =
                listOf(
                    ToolExchange(
                        listOf(first, second),
                        listOf(ToolResult("a", rawA), ToolResult("b", rawB)),
                        "",
                        null,
                    )
                )
            val projected = registry.contextView(canonical)
            assertEquals(1, projected.replacements)
            assertFalse(
                projected.exchanges
                    .first()
                    .results
                    .first()
                    .content
                    .contains("sensitive-existing-value")
            )
            assertEquals(rawA, canonical.first().results.first().content)
            assertEquals(rawB, projected.exchanges.first().results.last().content)
            repeat(2) { index ->
                val recalled =
                    JSONObject(
                        registry.execute(
                            ToolCall("recall-" + index, reader.id, """{"reference":"state-a"}""")
                        )
                    )
                assertTrue(recalled.getBoolean("not_current_screen"))
                assertEquals(
                    "sensitive-existing-value-state-a",
                    recalled.getJSONObject("original_result").getString("payload"),
                )
            }
            val otherTurn = ToolRegistry(listOf(reader), AiSettings())
            val missing =
                JSONObject(
                    otherTurn.execute(
                        ToolCall("new-turn", reader.id, """{"reference":"state-a"}""")
                    )
                )
            assertTrue(missing.getBoolean("failed"))
            assertFalse(missing.toString().contains("sensitive-existing-value"))
        }
}
