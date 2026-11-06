package com.agentlab.bex.layer04_agent_tools.capabilities.calendar

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer04_agent_tools.capabilities.calendar.src.*

private val id = """{"type":"integer","minimum":1}"""

/** get_calendar_event 的独立工具定义与执行入口。 */
class GetCalendarEvent(api: CalendarActions, approve: ToolApproval) : CalendarTool(
    operationDefinition("get_calendar_event", "用查询返回的event_id读取日程详情，不要猜测ID。", """{"event_id":$id}""", listOf("event_id")), api, approve) {
    override suspend fun perform(input: CalendarInvocation): String = with(input) {
        api.getEvent(number("event_id", 1, Long.MAX_VALUE))
    }
}
