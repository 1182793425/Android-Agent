package com.agentlab.bex.layer04_agent_tools.capabilities.alarm

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer04_agent_tools.capabilities.alarm.src.*

/** snooze_alarm 的独立工具定义与执行入口。 */
class SnoozeAlarm(api: AlarmActions, approve: ToolApproval) : AlarmTool(
    operationDefinition("snooze_alarm", "应用内确认后请求系统稍后提醒当前正在响铃的闹钟，不针对任意历史闹钟，也不修改日常响铃时间。请求结果无法验证。",
                """{"minutes":{"type":"integer","minimum":1,"maximum":60}}""", listOf("minutes")), api, approve) {
    override suspend fun perform(input: AlarmInvocation): String = with(input) {
        val minutes = number("minutes", 1, 60).toInt()
        if (!approved(mapOf("minutes" to minutes.toString()))) declined() else {
            api.snoozeAlarm(minutes); result("SNOOZE_REQUEST_SENT", false).toString()
        }
    }
}
