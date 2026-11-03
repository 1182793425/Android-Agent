package com.agentlab.bex.layer01_execution

import com.agentlab.bex.layer05_common.model.ExecutionSource

/** Any app entry point submits a typed command instead of calling the UI. */
data class SubmitAgentMessage(
    val text: String,
    val source: ExecutionSource,
)
