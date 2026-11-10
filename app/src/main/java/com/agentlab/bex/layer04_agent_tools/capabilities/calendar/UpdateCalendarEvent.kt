package com.agentlab.bex.layer04_agent_tools.capabilities.calendar

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer04_agent_tools.capabilities.calendar.src.*

private val string = """{"type":"string","maxLength":4000}"""
private val time = """{"type":"string","maxLength":64,"description":"包含UTC偏移的ISO8601时间"}"""
private val id = """{"type":"integer","minimum":1}"""

/** update_calendar_event 的独立工具定义与执行入口。 */
class UpdateCalendarEvent(api: CalendarActions, approve: ToolApproval) : CalendarTool(
    operationDefinition("update_calendar_event", "按event_id修改日程，在应用内展示旧内容与修改后内容并等待确认。只修改传入字段，至少提供一个修改字段。暂不修改全天、重复日程及其例外；并发变化会失败，必须重新查询确认。用户拒绝不得重试。",
                """{"event_id":$id,"title":$string,"start":$time,"end":$time,"location":$string,"description":$string}""", listOf("event_id")), api, approve) {
    override suspend fun perform(input: CalendarInvocation): String = with(input) {
        require(args.length() > 1) { "NO_CHANGES" }
        val previous = readEditableEvent()
        val old = previous.value
        fun oldText(key: String) = if (old.isNull(key)) "" else old.getString(key)
        val title = if (args.has("title")) text("title", 200) else oldText("title")
        require(title.isNotBlank())
        val start = if (args.has("start")) timestamp("start") else old.getLong("dtstart")
        val end = if (args.has("end")) timestamp("end") else old.getLong("dtend")
        require(end > start)
        val location = if (args.has("location")) text("location", 500) else oldText("eventLocation")
        val description = if (args.has("description")) text("description", 4000) else oldText("description")
        val fields = previous.fields.apply {
            putAll(mapOf("title" to title, "start" to displayCalendarTime(start), "end" to displayCalendarTime(end),
                "location" to location, "description" to description))
        }
        if (!approved(fields)) declined() else result("UPDATED", true)
            .put("affected", api.updateEvent(previous.id, previous.encoded, title, start, end, location, description)).toString()
    }
}
