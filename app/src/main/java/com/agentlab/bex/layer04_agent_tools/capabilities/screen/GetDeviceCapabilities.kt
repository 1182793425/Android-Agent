package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 读取无障碍、Shizuku、前台应用、锁屏与截图可用状态。 */
class GetDeviceCapabilities(private val api: ScreenActions) :
    ScreenTool(
        api,
        "get_device_capabilities",
        "读取无障碍、Shizuku、前台应用、锁屏与截图可用状态。",
        """{}""",
        listOf(),
        false,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return api.status()
    }
}
