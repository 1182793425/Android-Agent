package com.agentlab.bex

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.capabilities.location.GetCurrentLocation
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LocationToolTest {
    private val call = ToolCall("location-test", "get_current_location", "{}")

    @Test
    fun disabledCategoryCannotReadLocationEvenWhenInvokedDirectly() = runBlocking {
        var touched = false
        val tool =
            GetCurrentLocation(
                object : LocationActions {
                    override suspend fun current(): String {
                        touched = true
                        return "{}"
                    }
                }
            )
        val settings = AiSettings(enabledCapabilityTypes = emptySet())
        assertTrue(tool.discover(settings).isEmpty())
        assertTrue(JSONObject(tool.execute(call, ToolContext(settings))).getBoolean("failed"))
        assertFalse(touched)
        assertTrue(tool.approvalRequired)
    }

    @Test
    fun deniedSystemPermissionIsReturnedAsModelReadableError() = runBlocking {
        val tool =
            GetCurrentLocation(
                object : LocationActions {
                    override suspend fun current(): String =
                        throw SecurityException("LOCATION_PERMISSION_REQUIRED")
                }
            )
        val result = JSONObject(tool.execute(call, ToolContext(AiSettings())))
        assertEquals("PERMISSION_DENIED", result.getString("error"))
        assertTrue(result.getString("reason").contains("LOCATION_PERMISSION_REQUIRED"))
    }

    @Test
    fun cancellationPropagatesWithoutPretendingLocationSucceeded() = runBlocking {
        val tool =
            GetCurrentLocation(
                object : LocationActions {
                    override suspend fun current(): String = throw CancellationException("stopped")
                }
            )
        try {
            tool.execute(call, ToolContext(AiSettings()))
            fail("Cancellation must propagate")
        } catch (_: CancellationException) {}
    }
}
