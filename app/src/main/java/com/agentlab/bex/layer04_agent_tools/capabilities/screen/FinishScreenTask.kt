package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 提交屏幕任务结果供用户核实，不能将模型判断当作用户确认。等待用户选择成功、失败或不学习。 */
class FinishScreenTask(private val api: ScreenActions) :
    ScreenTool(
        api,
        "finish_screen_task",
        "提交屏幕任务结果供用户核实，不能将模型判断当作用户确认。等待用户选择成功、失败或不学习。",
        """{"summary":{"type":"string","maxLength":2000}}""",
        listOf("summary"),
        false,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return api.finish(conversation(context), args.getString("summary"))
    }
}
