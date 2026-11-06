package com.agentlab.bex.layer04_agent_tools.capabilities.calendar

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer04_agent_tools.capabilities.calendar.src.*

/** list_calendars 的独立工具定义与执行入口。 */
class ListCalendars(api: CalendarActions, approve: ToolApproval) : CalendarTool(
    operationDefinition("list_calendars", "列出已授权的日历账户及是否可写，不创建日历账户。", "{}"), api, approve) {
    override suspend fun perform(input: CalendarInvocation): String = with(input) {
        api.listCalendars()
    }
}
