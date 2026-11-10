package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 按当前观察的屏幕像素坐标点击，仅节点无法表达时使用；backend明确选择accessibility或shizuku，失败不自动降级重放。图片坐标必须来自同一observation的capture_screen；动态页面点击前会比较目标邻域，不要求其他区域静止。DYNAMIC_COORDINATE_REQUIRES_CAPTURE_SCREEN时先截图；COORDINATE_TARGET_CHANGED_REOBSERVE时重新观察、截图并重新定位，不复用旧坐标。 */
class TapScreen(private val api: ScreenActions) :
    ScreenTool(
        api,
        "tap_screen",
        "按当前观察的屏幕像素坐标点击，仅节点无法表达时使用；backend明确选择accessibility或shizuku，失败不自动降级重放。图片坐标必须来自同一observation的capture_screen；动态页面点击前会比较目标邻域，不要求其他区域静止。DYNAMIC_COORDINATE_REQUIRES_CAPTURE_SCREEN时先截图；COORDINATE_TARGET_CHANGED_REOBSERVE时重新观察、截图并重新定位，不复用旧坐标。",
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
