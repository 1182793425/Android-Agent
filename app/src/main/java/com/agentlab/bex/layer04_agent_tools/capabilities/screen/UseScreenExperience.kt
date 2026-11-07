package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.ScreenActions
import org.json.JSONObject

/** 当前任务引用已确认且匹配版本和界面的经验，仍需逐步观察验证。 */
class UseScreenExperience(private val api: ScreenActions) :
    ScreenTool(
        api,
        "use_screen_experience",
        "引用与当前屏幕版本和指纹匹配的已确认经验，复用效果由用户确认统计，不自动执行经验中的动作。",
        """{"id":{"type":"string","maxLength":64}}""",
        listOf("id"),
        false,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext) =
        api.useExperience(conversation(context), args.getString("id"))
}
