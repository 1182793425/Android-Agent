package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 将当前观察对应的屏幕截图发送给本轮模型视觉输入；图片只在内存，不写入日志或经验。需要当前模型支持图片；失败不能声称看到了图片。 */
class CaptureScreen(private val api: ScreenActions) :
    ScreenTool(
        api,
        "capture_screen",
        "将当前观察对应的屏幕截图发送给本轮模型视觉输入；图片只在内存，不写入日志或经验。需要当前模型支持图片；失败不能声称看到了图片。",
        """{"observation":{"type":"string","maxLength":200}}""",
        listOf("observation"),
        true,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        val frame = api.screenshot(conversation(context), args.getString("observation"))
        context.recordVisionFrame(frame)
        return JSONObject()
            .put("status", "IMAGE_ATTACHED_TO_NEXT_REQUEST")
            .put("observation_method", "SCREENSHOT_IMAGE")
            .put("observation", args.getString("observation"))
            .put("image_description", frame.description)
            .put("verified", false)
            .toString()
    }
}
