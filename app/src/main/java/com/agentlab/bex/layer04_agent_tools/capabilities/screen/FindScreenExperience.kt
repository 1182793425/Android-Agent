package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 查找对应应用的已确认经验与候选记录；经验不是授权，不匹配当前版本或界面时不能直接回放。 */
class FindScreenExperience(private val api: ScreenActions) :
    ScreenTool(
        api,
        "find_screen_experience",
        "查找对应应用的已确认经验与候选记录；经验不是授权，不匹配当前版本或界面时不能直接回放。",
        """{"package":{"type":"string","maxLength":200},"query":{"type":"string","maxLength":120}}""",
        listOf("package", "query"),
        false,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return api.experiences(args.getString("package"), args.getString("query"))
    }
}
