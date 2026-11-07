package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 按当前观察的屏幕像素坐标点击，仅节点无法表达时使用；backend明确选择accessibility或shizuku，失败不自动降级重放。 */
class TapScreen(private val api: ScreenActions) :
    ScreenTool(
        api,
        "tap_screen",
        "按当前观察的屏幕像素坐标点击，仅节点无法表达时使用；backend明确选择accessibility或shizuku，失败不自动降级重放。",
        """{"observation":{"type":"string","maxLength":200},"x":{"type":"integer","minimum":0,"maximum":20000},"y":{"type":"integer","minimum":0,"maximum":20000},"backend":{"type":"string","enum":["accessibility","shizuku"]}}""",
        listOf("observation", "x", "y", "backend"),
        true,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return api.act(
            conversation(context),
            args.getString("observation"),
            ScreenAction(
                "tap",
                x = args.getInt("x"),
                y = args.getInt("y"),
                backend = args.getString("backend"),
            ),
        )
    }
}
