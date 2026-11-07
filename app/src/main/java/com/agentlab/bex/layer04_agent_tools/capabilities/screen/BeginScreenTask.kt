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
        "开始独占屏幕任务，声明目的和逗号分隔的应用包名范围；只允许这些应用内操作。learn=1允许记录去除输入正文的经验，0不学习。",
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
