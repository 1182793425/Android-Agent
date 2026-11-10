package com.agentlab.bex.layer04_agent_tools.capabilities.alarm

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer04_agent_tools.capabilities.alarm.src.*

/** show_alarms 的独立工具定义与执行入口。 */
class ShowAlarms(api: AlarmActions, approve: ToolApproval) : AlarmTool(
    operationDefinition("show_alarms", "用户明确需要查看/手动修改系统闹钟时，应用内确认后打开系统闹钟列表。不能返回列表内容给模型，不是自动修改或删除。", "{}"), api, approve) {
    override suspend fun perform(input: AlarmInvocation): String = with(input) {
        if (!approved(emptyMap())) declined() else { api.showAlarms(); result("SYSTEM_ALARM_LIST_REQUESTED", false).toString() }
    }
}
