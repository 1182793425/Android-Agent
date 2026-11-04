package com.agentlab.bex.layer04_agent.connections

import com.agentlab.bex.layer05_common.model.*

/** Search backend is separate from the conversation model protocol. */
interface WebConnection {
    fun supports(profile: ModelProfile): Boolean
    suspend fun search(profile: ModelProfile, query: String, count: Int): WebEvidence
    suspend fun fetch(profile: ModelProfile, url: String): WebEvidence
}
