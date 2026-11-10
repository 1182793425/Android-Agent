package com.agentlab.bex.layer04_agent_tools.capabilities.alarm

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer04_agent_tools.capabilities.alarm.src.*

private val string = """{"type":"string","maxLength":4000}"""

/** dismiss_alarm 的独立工具定义与执行入口。 */
class DismissAlarm(api: AlarmActions, approve: ToolApproval) : AlarmTool(
    operationDefinition("dismiss_alarm", "应用内确认后按标签请求系统解除闹钟，系统可按包含关系匹配。多条匹配时系统可能要求选择；这不是删除闹钟记录，不能声明已删除或已验证关闭。不要用此操作模拟修改闹钟。",
                """{"label":$string}""", listOf("label")), api, approve) {
    override suspend fun perform(input: AlarmInvocation): String = with(input) {
        val label = text("label", 200).also { require(it.isNotBlank()) }
        if (!approved(mapOf("label" to label))) declined() else {
            api.dismissAlarm(label); result("DISMISS_REQUEST_SENT", false).put("message", "请求已发送，无法验证是否解除，不代表删除记录。").toString()
        }
    }
}
