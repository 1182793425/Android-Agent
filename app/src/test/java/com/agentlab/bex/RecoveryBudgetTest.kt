package com.agentlab.bex

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.types.FunctionCallTool
import com.agentlab.bex.layer06_common.model.*
import org.junit.Assert.*
import org.junit.Test

class RecoveryBudgetTest {
    @Test fun recoveryRequiresCapabilityOptInAndIsGrantedOnlyOnce() {
        val tool = object : FunctionCallTool {
            override val id = "sample"
            override fun executionDescriptor(call: ToolCall) = ToolExecutionDescriptor(ToolDisplayKind.OTHER)
            override fun discover(settings: AiSettings) = listOf(ToolDefinition("sample", "sample", """{"type":"object"}"""))
            override suspend fun execute(call: ToolCall, context: ToolContext) = "{}"
            override fun allowsFailureRecovery(call: ToolCall, result: String) = result == "safe-recovery"
        }
        val registry = ToolRegistry(listOf(tool), AiSettings())
        val call = ToolCall("c1", "sample", "{}")
        assertFalse(registry.allowFailureRecovery(call, "other-failure"))
        assertFalse(registry.allowFailureRecovery(call.copy(name = "unknown"), "safe-recovery"))
        assertTrue(registry.allowFailureRecovery(call, "safe-recovery"))
        assertFalse(registry.allowFailureRecovery(call.copy(id = "c2"), "safe-recovery"))
    }
}
