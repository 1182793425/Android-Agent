package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.ScreenActions
import org.json.JSONObject

/** 遇到验证码、无法确认的界面或用户需要示范时主动交还操作权。 */
class RequestScreenTakeover(private val api: ScreenActions) :
    ScreenTool(
        api,
        "request_screen_takeover",
        "暂停屏幕操作并请求用户接管，说明障碍；用户明确继续后才恢复，不自行绕过验证码。",
        """{"reason":{"type":"string","maxLength":1000}}""",
        listOf("reason"),
        false,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext) =
        api.handoff(conversation(context), args.getString("reason"))
}
