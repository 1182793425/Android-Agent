package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 请求用户授权已运行的 Shizuku，不会自动启动或提权。 */
class AuthorizeShizuku(private val api: ScreenActions) :
    ScreenTool(
        api,
        "authorize_shizuku",
        "请求用户授权已运行的 Shizuku，不会自动启动或提权。",
        """{}""",
        listOf(),
        true,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return api.authorizeShizuku()
    }
}
