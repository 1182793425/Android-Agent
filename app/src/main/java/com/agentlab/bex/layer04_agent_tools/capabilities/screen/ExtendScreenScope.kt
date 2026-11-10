package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.ScreenActions
import org.json.JSONObject

/** 跨应用任务遇到新的目标或系统选择器时，通过批准扩展范围，不绕过原有租约。 */
class ExtendScreenScope(private val api: ScreenActions) :
    ScreenTool(
        api,
        "extend_screen_scope",
        "当前任务需要进入另一个应用时，明确请求将准确包名加入任务范围，逗号分隔；批准后必须重新观察，不改变任务目标和时限。",
        """{"packages":{"type":"string","maxLength":1600}}""",
        listOf("packages"),
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext) =
        api.extendScope(conversation(context), args.getString("packages"))
}
