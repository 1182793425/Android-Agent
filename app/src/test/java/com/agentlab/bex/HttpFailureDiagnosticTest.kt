package com.agentlab.bex

import com.agentlab.bex.layer03_agent.protocol.AiException
import com.agentlab.bex.layer06_common.model.*
import org.junit.Assert.*
import org.junit.Test

class HttpFailureDiagnosticTest {
    @Test fun logsHttpStatusAndFailureCategoryWithoutResponsePayload() {
        val error = AiException(ChatFailure.REQUEST_REJECTED, 400)
        val entry = ExecutionLog.record(stage = "model", outcome = "FAILED", error = error)
        assertTrue(entry.location.contains("REQUEST_REJECTED:HTTP_400"))
        assertFalse(entry.location.contains("latitude"))
    }
    @Test fun localFailuresDoNotInventHttpStatus() {
        assertEquals("RESPONSE", AiException(ChatFailure.RESPONSE).diagnosticCode)
        assertEquals("RESPONSE", AiException(ChatFailure.RESPONSE, -1).diagnosticCode)
    }
}
