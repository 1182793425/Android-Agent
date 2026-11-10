package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 开始独占屏幕任务，声明不包含待输入原文的简短任务目的和逗号分隔的应用包名范围；只允许这些应用内操作。learn仅表示学习意愿，默认不学习；实际需用户在屏幕操作页开启本次学习。 */
class BeginScreenTask(private val api: ScreenActions) :
    ScreenTool(
        api,
        "begin_screen_task",
        "建立屏幕任务并声明目标包名范围，不会自动打开应用；随后先用open_app打开本次目标包，再observe_screen。自动返回BEX后也必须重新打开目标应用。learn仅表示学习意愿，实际学习默认关闭，需用户在任务页开启。",
        """{"goal":{"type":"string","maxLength":2000},"packages":{"type":"string","maxLength":1600},"learn":{"type":"integer","minimum":0,"maximum":1}}""",
        listOf("goal", "packages", "learn"),
        true,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return api.begin(
            conversation(context),
            requireNotNull(context.turnId),
            args.getString("goal"),
            args.getString("packages"),
            args.getInt("learn") == 1,
        )
    }
}
