package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 打开无障碍设置，请用户手动启用服务；返回不代表已启用。 */
class EnableScreenAccess(private val api: ScreenActions) :
    ScreenTool(
        api,
        "enable_screen_access",
        "打开无障碍设置，请用户手动启用服务；返回不代表已启用。",
        """{}""",
        listOf(),
        true,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return api.enableAccessibility()
    }
}
