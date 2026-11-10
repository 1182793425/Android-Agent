package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 滚动当前节点，方向 forward/backward，之后重新观察。 */
class ScrollScreenNode(private val api: ScreenActions) :
    ScreenTool(
        api,
        "scroll_screen_node",
        "滚动当前节点，方向 forward/backward，之后重新观察。",
        """{"observation":{"type":"string","maxLength":200},"node":{"type":"string","maxLength":200},"direction":{"type":"string","enum":["forward","backward"]}}""",
        listOf("observation", "node", "direction"),
        true,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        val direction = args.getString("direction")
        require(direction in setOf("forward", "backward"))
        return api.act(
            conversation(context),
            args.getString("observation"),
            ScreenAction("scroll_" + direction, node = args.getString("node")),
        )
    }
}
