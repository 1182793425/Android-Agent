package com.agentlab.bex.layer04_agent_tools.capabilities.screen

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.capabilities.screen.src.ScreenTool
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject

/**
 * 有界等待界面变化或指定可见文字出现；可等待广告关闭入口，不盲目反复点击。空text表示等待指纹变化；actionable=1要求文字对应控件已启用可交互，适合等待广告关闭按钮，超时返回未满足。
 */
class WaitForScreen(private val api: ScreenActions) :
    ScreenTool(
        api,
        "wait_for_screen",
        "有界等待界面变化或指定可见文字出现；可等待广告关闭入口，不盲目反复点击。空text表示等待指纹变化，超时返回未满足。",
        """{"observation":{"type":"string","maxLength":200},"text":{"type":"string","maxLength":160},"timeout_ms":{"type":"integer","minimum":250,"maximum":20000},"actionable":{"type":"integer","minimum":0,"maximum":1}}""",
        listOf("observation", "text", "timeout_ms"),
        false,
    ) {
    override suspend fun run(args: JSONObject, context: ToolContext): String {
        return projectScreen(
            api.waitFor(
                conversation(context),
                args.getString("observation"),
                args.getString("text"),
                args.getLong("timeout_ms"),
                args.optInt("actionable", 0) == 1,
            ),
            context,
        )
    }
}
