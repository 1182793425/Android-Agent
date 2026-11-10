package com.agentlab.bex

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class VisionFrameLifecycleTest {
    @Test
    fun failedCallsDoNotPublishPicturesAndSuccessfulFramesAreConsumedOnce() = runBlocking {
        var fail = true
        val tool =
            object : FunctionCallTool {
                override val id = "picture"
                override val approvalRequired = false

                override fun discover(settings: AiSettings) =
                    listOf(ToolDefinition(id, "test", """{"type":"object"}"""))

                override fun executionDescriptor(call: ToolCall) =
                    ToolExecutionDescriptor(ToolDisplayKind.OTHER)

                override suspend fun execute(call: ToolCall, context: ToolContext): String {
                    context.recordVisionFrame(VisionFrame("image/jpeg", "YQ==", "frame"))
                    return if (fail) """{"failed":true}""" else "{}"
                }
            }
        val registry = ToolRegistry(listOf(tool), AiSettings())
        registry.execute(ToolCall("first", "picture", "{}"))
        assertTrue(registry.takeVisionFrames().isEmpty())
        fail = false
        registry.execute(ToolCall("second", "picture", "{}"))
        assertEquals(1, registry.takeVisionFrames().size)
        assertTrue(registry.takeVisionFrames().isEmpty())
    }

    @Test
    fun releasedContextsDiscardLatePictures() {
        var published = 0
        val context = ToolContext(AiSettings(), onVisionFrame = { published++ })
        context.releaseResources()
        context.recordVisionFrame(VisionFrame("image/jpeg", "YQ==", "late"))
        assertEquals(0, published)
    }
}
