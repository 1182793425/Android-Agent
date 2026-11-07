package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 使用设置文本接口填写非密码输入框并回读验证，不模拟输入法逐字敲击；输入正文不进入经验。 */
class SetScreenText(private val api: ScreenActions) :
    ScreenTool(
        api,
        "set_screen_text",
        "使用设置文本接口填写非密码输入框并回读验证，不模拟输入法逐字敲击；输入正文不进入经验。",
        """{"observation":{"type":"string","maxLength":200},"node":{"type":"string","maxLength":200},"text":{"type":"string","maxLength":4000}}""",
        listOf("observation", "node", "text"),
        true,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return api.act(
            conversation(context),
            args.getString("observation"),
            ScreenAction("set_text", node = args.getString("node"), text = args.getString("text")),
        )
    }
}
