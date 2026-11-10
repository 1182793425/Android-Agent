package com.agentlab.bex.layer04_agent_tools.capabilities.calendar

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer04_agent_tools.capabilities.calendar.src.*

private val id = """{"type":"integer","minimum":1}"""

/** delete_calendar_event 的独立工具定义与执行入口。 */
class DeleteCalendarEvent(api: CalendarActions, approve: ToolApproval) : CalendarTool(
    operationDefinition("delete_calendar_event", "按event_id删除单个普通日程，展示实际内容并等待应用内确认。暂不删除全天、重复日程及其例外；拒绝或并发变化不得重试。",
                """{"event_id":$id}""", listOf("event_id")), api, approve) {
    override suspend fun perform(input: CalendarInvocation): String = with(input) {
        val previous = readEditableEvent()
        if (!approved(previous.fields)) declined() else result("DELETED", true)
            .put("affected", api.deleteEvent(previous.id, previous.encoded)).toString()
    }
}
