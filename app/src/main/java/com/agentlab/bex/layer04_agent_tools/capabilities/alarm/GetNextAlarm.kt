package com.agentlab.bex.layer04_agent_tools.capabilities.alarm

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer04_agent_tools.capabilities.alarm.src.*

/** get_next_alarm 的独立工具定义与执行入口。 */
class GetNextAlarm(api: AlarmActions, approve: ToolApproval) : AlarmTool(
    operationDefinition("get_next_alarm", "读取Android公开的下一次闹钟时间。不能读取完整系统闹钟列表、标签或重复设置，不能把空结果当作没有任何闹钟。", "{}"), api, approve) {
    override suspend fun perform(input: AlarmInvocation): String = with(input) {
        api.getNextAlarm()
    }
}
