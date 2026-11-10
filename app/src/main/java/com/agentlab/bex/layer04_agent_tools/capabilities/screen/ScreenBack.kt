package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/** 在授权应用当前快照执行系统返回，随后重新观察，不能用旧目标继续操作。 */
class ScreenBack(private val api: ScreenActions) :
    ScreenTool(
        api,
        "screen_back",
        "在授权应用当前快照执行系统返回，随后重新观察，不能用旧目标继续操作。",
        """{"observation":{"type":"string","maxLength":200},"backend":{"type":"string","enum":["accessibility","shizuku"]}}""",
        listOf("observation", "backend"),
        true,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return api.act(
            conversation(context),
            args.getString("observation"),
            ScreenAction("back", backend = args.getString("backend")),
        )
    }
}
