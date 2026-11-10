package com.agentlab.bex.layer04_agent_tools.capabilities.calendar.src

import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/** 只读取、校验和生成确认预览，不执行写操作。 */
internal data class CalendarEventSnapshot(val id: Long, val encoded: String, val value: JSONObject,
    val fields: LinkedHashMap<String, String>)

internal fun displayCalendarTime(ms: Long): String = Instant.ofEpochMilli(ms)
    .atZone(ZoneId.systemDefault()).toOffsetDateTime().toString()

internal suspend fun CalendarInvocation.readEditableEvent(): CalendarEventSnapshot {
    val id = number("event_id", 1, Long.MAX_VALUE)
    val encoded = api.getEvent(id)
    val old = JSONObject(encoded)
    require(old.optInt("allDay") == 0 && old.optString("rrule").let { it.isBlank() || it == "null" } &&
        old.optString("rdate").let { it.isBlank() || it == "null" } && old.isNull("original_id") && old.optInt("deleted") == 0) {
        "UNSUPPORTED_EVENT: 暂不修改或删除全天、重复、重复例外和已删除日程"
    }
    fun text(key: String) = if (old.isNull(key)) "" else old.getString(key)
    val preview = "${text("title")}\n${displayCalendarTime(old.getLong("dtstart"))} — ${displayCalendarTime(old.getLong("dtend"))}\n${text("eventLocation")}\n${text("description")}"
    return CalendarEventSnapshot(id, encoded, old, linkedMapOf("previous" to preview))
}
