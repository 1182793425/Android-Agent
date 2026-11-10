package com.agentlab.bex.layer04_agent_tools.capabilities.calendar

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer04_agent_tools.capabilities.calendar.src.*

private val time = """{"type":"string","maxLength":64,"description":"包含UTC偏移的ISO8601时间"}"""

/** list_calendar_events 的独立工具定义与执行入口。 */
class ListCalendarEvents(api: CalendarActions, approve: ToolApproval) : CalendarTool(
    operationDefinition("list_calendar_events", "查询时间区间内的日程实例，包含重复日程展开结果。时间必须带偏移，区间最多366天，最多返回100条；truncated=true 时缩小范围，不能当作全部结果。",
                """{"start":$time,"end":$time,"limit":{"type":"integer","minimum":1,"maximum":100}}""", listOf("start", "end")), api, approve) {
    override suspend fun perform(input: CalendarInvocation): String = with(input) {
        val start = timestamp("start")
        val end = timestamp("end")
        require(end > start && Math.subtractExact(end, start) <= 366L * 86_400_000) { "INVALID_TIME_RANGE" }
        api.listEvents(start, end, if (args.has("limit")) number("limit", 1, 100).toInt() else 50)
    }
}
