package com.agentlab.bex.layer04_agent_tools.capabilities.calendar

import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer06_common.model.*
import com.agentlab.bex.layer04_agent_tools.capabilities.calendar.src.*
import org.json.JSONObject
import java.time.OffsetDateTime

/** create_calendar_event 的独立工具定义与执行入口。 */
class CreateCalendarEvent(api: CalendarActions, approve: ToolApproval) : CalendarTool(
    ToolDefinition("create_calendar_event",
            "在应用内确认并选择日历后直接保存日程；首次需要用户授予系统日历权限。start/end 必须是包含 UTC 偏移的 ISO8601 时间，如 2026-11-06T09:00:00+08:00；end 必须晚于 start。仅支持有起止时间的日程，只有结果 saved=true 时才能说明已保存。读取和修改使用对应操作，不支持重复或全天日程的创建。",
            """{"type":"object","properties":{"title":{"type":"string","minLength":1,"maxLength":200},"start":{"type":"string","maxLength":64},"end":{"type":"string","maxLength":64},"location":{"type":"string","maxLength":500},"description":{"type":"string","maxLength":4000}},"required":["title","start","end"],"additionalProperties":false}"""), api, approve, requiresPermission = false) {
    override suspend fun perform(input: CalendarInvocation): String = with(input) {
        require(context.settings.calendarEnabled) { "TOOL_DISABLED" }
        require(args.keys().asSequence().all { it in setOf("title", "start", "end", "location", "description") }) { "未知参数" }
        val title = text("title", 200, true)
        val start = OffsetDateTime.parse(text("start", 64, true)).toInstant().toEpochMilli()
        val end = OffsetDateTime.parse(text("end", 64, true)).toInstant().toEpochMilli()
        require(end > start) { "结束时间必须晚于开始时间" }
        val location = text("location", 500)
        val description = text("description", 4000)

        val fields = mapOf("title" to title, "start" to text("start", 64, true), "end" to text("end", 64, true),
            "location" to location, "description" to description)
        if (!api.hasCalendarPermission() &&
            (approve(context, "calendar_permission", fields, emptyList()) == null || !api.requestCalendarPermission())) {
            declined()
        } else {
            val calendars = api.writableCalendars()
            require(calendars.isNotEmpty()) { "NO_WRITABLE_CALENDAR: 没有可写日历，请先配置系统日历账户" }
            val selected = approve(context, call.name, fields, calendars)
            if (selected == null) declined() else {
                val uri = api.createEvent(selected.toLong(), title, start, end, location, description)
                JSONObject().put("status", "CREATED").put("saved", true).put("verified", true)
                    .put("event_uri", uri).put("message", "日程已写入用户选择的日历；不保证云端同步或提醒触发，不要重复创建。").toString()
            }
        }
    }
}
