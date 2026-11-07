package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 点击当前快照节点，结果只代表动作受理，必须重新观察验证效果。 */
class ClickScreenNode(private val api: ScreenActions) :
    ScreenTool(
        api,
        "click_screen_node",
        "点击当前快照节点，结果只代表动作受理，必须重新观察验证效果。",
        """{"observation":{"type":"string","maxLength":200},"node":{"type":"string","maxLength":200}}""",
        listOf("observation", "node"),
        true,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return api.act(
            conversation(context),
            args.getString("observation"),
            ScreenAction("click", node = args.getString("node")),
        )
    }
}
