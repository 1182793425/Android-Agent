package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 读取BEX无障碍开关与服务连接、Shizuku、前台应用、锁屏及截图状态。accessibility=false仅表示服务当前未连接；必须结合accessibility_enabled和accessibility_state区分未启用、已启用未连接与未知状态，不把断连直接称为未授权。 */
class GetDeviceCapabilities(private val api: ScreenActions) :
    ScreenTool(
        api,
        "get_device_capabilities",
        "读取BEX无障碍开关与服务连接、Shizuku、前台应用、锁屏及截图状态。accessibility=false仅表示服务当前未连接；必须结合accessibility_enabled和accessibility_state区分未启用、已启用未连接与未知状态，不把断连直接称为未授权。",
        """{}""",
        listOf(),
        false,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return api.status()
    }
}
