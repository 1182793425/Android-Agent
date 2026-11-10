package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 长按当前快照节点，之后需要重新观察。 */
class LongClickScreenNode(private val api: ScreenActions) :
    ScreenTool(
        api,
        "long_click_screen_node",
        "长按当前快照节点，之后需要重新观察。",
        """{"observation":{"type":"string","maxLength":200},"node":{"type":"string","maxLength":200}}""",
        listOf("observation", "node"),
        true,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return api.act(
            conversation(context),
            args.getString("observation"),
            ScreenAction("long_click", node = args.getString("node")),
        )
    }
}
