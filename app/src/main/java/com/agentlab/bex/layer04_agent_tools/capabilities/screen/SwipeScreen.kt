package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 按当前观察的屏幕像素坐标滑动；后端明确选择，结果需重新观察。 */
class SwipeScreen(private val api: ScreenActions) :
    ScreenTool(
        api,
        "swipe_screen",
        "按当前观察的屏幕像素坐标滑动；后端明确选择，结果需重新观察。",
        """{"observation":{"type":"string","maxLength":200},"x":{"type":"integer","minimum":0,"maximum":20000},"y":{"type":"integer","minimum":0,"maximum":20000},"end_x":{"type":"integer","minimum":0,"maximum":20000},"end_y":{"type":"integer","minimum":0,"maximum":20000},"backend":{"type":"string","enum":["accessibility","shizuku"]}}""",
        listOf("observation", "x", "y", "end_x", "end_y", "backend"),
        true,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return api.act(
            conversation(context),
            args.getString("observation"),
            ScreenAction(
                "swipe",
                x = args.getInt("x"),
                y = args.getInt("y"),
                endX = args.getInt("end_x"),
                endY = args.getInt("end_y"),
                backend = args.getString("backend"),
            ),
        )
    }
}
