package com.agentlab.bex.layer04_agent_tools.capabilities.websearch.src

import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer04_agent_tools.ToolContext

/** 网页服务厂商适配接口，统一搜索与正文读取能力。 */
interface WebSearchProvider {
    fun supports(profile: ModelProfile): Boolean
    suspend fun search(profile: ModelProfile, query: String, count: Int, context: ToolContext): WebEvidence
    suspend fun fetch(profile: ModelProfile, url: String, context: ToolContext): WebEvidence
}
