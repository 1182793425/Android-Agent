package com.agentlab.bex.layer04_agent_tools.capabilities.websearch.src

import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer04_agent_tools.ToolContext

/** 网页服务协议适配接口，统一搜索与正文读取能力。 */
interface WebSearchProvider {
    val protocolId: String
    fun supports(profile: WebSearchSource): Boolean
    suspend fun search(profile: WebSearchSource, query: String, count: Int, context: ToolContext): WebEvidence
    suspend fun fetch(profile: WebSearchSource, url: String, context: ToolContext): WebEvidence
}
