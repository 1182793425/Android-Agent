package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 观察授权任务内当前界面的节点、边界、快照ID和版本；编辑框正文不返回。返回TASK_APP_NOT_FOREGROUND时先open_app打开目标包再观察；这不表示权限被拒，不能重复观察BEX窗口。 */
class ObserveScreen(private val api: ScreenActions) :
    ScreenTool(
        api,
        "observe_screen",
        "观察授权任务内当前界面的节点、边界、快照ID和版本；编辑框正文不返回。返回TASK_APP_NOT_FOREGROUND时先open_app打开目标包再观察；这不表示权限被拒，不能重复观察BEX窗口。",
        """{}""",
        listOf(),
        false,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return projectScreen(api.observe(conversation(context)), context)
    }
}
