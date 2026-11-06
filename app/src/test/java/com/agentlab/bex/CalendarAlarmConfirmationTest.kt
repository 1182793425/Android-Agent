package com.agentlab.bex

import com.agentlab.bex.layer04_agent_tools.ToolContext
import com.agentlab.bex.layer04_agent_tools.*
import com.agentlab.bex.layer04_agent_tools.capabilities.alarm.*
import com.agentlab.bex.layer04_agent_tools.capabilities.calendar.*
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class CalendarAlarmConfirmationTest {
    private class FakeActions : AlarmActions, CalendarActions {
        var alarms = 0
        var events = 0
        var permission = true
        var requestedPermission = false
        var selectedCalendar = 0L
        var updates = 0
        var deletions = 0
        var resultingLocation = ""
        override fun hasCalendarPermission() = permission
        override suspend fun requestCalendarPermission(): Boolean { requestedPermission = true; return permission }
        override suspend fun createAlarm(hour: Int, minute: Int, label: String, weekdays: List<Int>) { alarms++ }
        override suspend fun writableCalendars() = listOf(ConfirmationChoice("7", "Personal"), ConfirmationChoice("9", "Work"))
        override suspend fun createEvent(calendarId: Long, title: String, start: Long, end: Long, location: String, description: String): String {
            events++; selectedCalendar = calendarId
            return "content://com.android.calendar/events/42"
        }
        override suspend fun listCalendars() = "{\"calendars\":[]}"
        override suspend fun listEvents(start: Long, end: Long, limit: Int) = "{\"events\":[],\"truncated\":false}"
        override suspend fun getNextAlarm() = "{\"trigger_time_ms\":null,\"full_list_available\":false}"
        override suspend fun showAlarms() {}
        override suspend fun dismissAlarm(label: String) {}
        override suspend fun snoozeAlarm(minutes: Int) {}
        override suspend fun getEvent(id: Long) = """{"_id":42,"calendar_id":7,"title":"Before","dtstart":1794013200000,"dtend":1794016800000,"eventLocation":"Original place","description":"Original notes","allDay":0,"deleted":0}"""
        override suspend fun updateEvent(id: Long, expected: String, title: String, start: Long, end: Long, location: String, description: String): Int {
            updates++; resultingLocation = location
            assertEquals("After", title)
            assertEquals("Original notes", description)
            return 1
        }
        override suspend fun deleteEvent(id: Long, expected: String): Int { deletions++; return 1 }
    }
    /** 测试只按注册的单操作名称选择工具，不代替生产注册表。 */
    private class TestTools(api: FakeActions, approve: ToolApproval) {
        val alarms = listOf(CreateAlarm(api, approve), GetNextAlarm(api, approve), ShowAlarms(api, approve), DismissAlarm(api, approve), SnoozeAlarm(api, approve))
        val calendars = listOf(CreateCalendarEvent(api, approve), ListCalendars(api, approve), ListCalendarEvents(api, approve), GetCalendarEvent(api, approve), UpdateCalendarEvent(api, approve), DeleteCalendarEvent(api, approve))
        suspend fun execute(call: ToolCall, context: ToolContext): String =
            (alarms + calendars).single { it.id == call.name }.execute(call, context)
    }
    private val context get() = ToolContext(AiSettings(), conversationId = "chat", turnId = "turn")
    private val alarm = ToolCall("alarm", "create_alarm", """{"hour":9,"minute":30,"label":"Wake up"}""")
    private val event = ToolCall("event", "create_calendar_event",
        """{"title":"Meeting","start":"2026-11-07T09:00:00+08:00","end":"2026-11-07T10:00:00+08:00"}""")

    @Test fun refusingDoesNotPerformAction() = runBlocking {
        val api = FakeActions()
        val tool = TestTools(api) { _, _, _, _ -> null }
        assertEquals("USER_DECLINED", JSONObject(tool.execute(alarm, context)).getString("error"))
        assertEquals("USER_DECLINED", JSONObject(tool.execute(event, context)).getString("error"))
        assertEquals(0, api.alarms)
        assertEquals(0, api.events)
    }

    @Test fun alarmWaitsForExplicitApproval() = runBlocking {
        val api = FakeActions()
        val entered = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<String?>()
        val tool = TestTools(api) { ctx, operation, fields, _ ->
            assertEquals("chat", ctx.conversationId)
            assertEquals("create_alarm", operation)
            assertEquals("09:30", fields["time"])
            entered.complete(Unit)
            answer.await()
        }
        val task = async { tool.execute(alarm, context) }
        withTimeout(5_000) { entered.await() }
        assertEquals(0, api.alarms)
        answer.complete("confirm")
        assertEquals("ALARM_REQUEST_SENT", JSONObject(task.await()).getString("status"))
        assertEquals(1, api.alarms)
    }

    @Test fun calendarWritesOnlyUserSelectedCalendar() = runBlocking {
        val api = FakeActions()
        val tool = TestTools(api) { _, operation, fields, choices ->
            assertEquals("create_calendar_event", operation)
            assertEquals("Meeting", fields["title"])
            assertEquals(listOf("7", "9"), choices.map { it.id })
            "9"
        }
        assertTrue(JSONObject(tool.execute(event, context)).getBoolean("saved"))
        assertEquals(9L, api.selectedCalendar)
        assertEquals(1, api.events)
    }

    @Test fun permissionRefusalDoesNotReadOrWriteCalendar() = runBlocking {
        val api = FakeActions().apply { permission = false }
        val tool = TestTools(api) { _, operation, _, _ ->
            assertEquals("calendar_permission", operation)
            null
        }
        tool.execute(event, context)
        assertFalse(api.requestedPermission)
        assertEquals(0, api.events)
    }

    @Test fun cancelledWaitingDoesNotExecuteLateApproval() = runBlocking {
        val api = FakeActions()
        val entered = CompletableDeferred<Unit>()
        val tool = TestTools(api) { _, _, _, _ -> entered.complete(Unit); awaitCancellation() }
        val task = launch { tool.execute(alarm, context) }
        withTimeout(5_000) { entered.await() }
        task.cancelAndJoin()
        assertTrue(task.isCancelled)
        assertEquals(0, api.alarms)
    }

    @Test fun eachModelOperationHasIndependentRegistrationAndDomainSwitch() {
        val tools = TestTools(FakeActions()) { _, _, _, _ -> null }
        val settings = AiSettings()
        val all = tools.alarms + tools.calendars
        assertEquals(11, all.size)
        assertEquals(11, all.map { it.id }.distinct().size)
        all.forEach { tool -> assertEquals(tool.id, tool.discover(settings).single().name) }
        assertTrue(tools.alarms.all { it.discover(settings.copy(alarmEnabled = false)).isEmpty() })
        assertTrue(tools.calendars.all { it.discover(settings.copy(alarmEnabled = false)).isNotEmpty() })
        assertTrue(tools.calendars.all { it.discover(settings.copy(calendarEnabled = false)).isEmpty() })
        assertTrue(tools.alarms.all { it.discover(settings.copy(calendarEnabled = false)).isNotEmpty() })
    }

    @Test fun changingTitlePreservesUnspecifiedFieldsAndShowsPreviousContent() = runBlocking {
        val api = FakeActions()
        val tool = TestTools(api) { _, operation, fields, _ ->
            assertEquals("update_calendar_event", operation)
            assertTrue(fields.getValue("previous").contains("Before"))
            assertEquals("After", fields["title"])
            "confirm"
        }
        val result = JSONObject(tool.execute(ToolCall("update", "update_calendar_event", """{"event_id":42,"title":"After"}"""), context))
        assertEquals("UPDATED", result.getString("status"))
        assertEquals("Original place", api.resultingLocation)
        assertEquals(1, api.updates)
    }

    @Test fun refusingDeleteDoesNotWrite() = runBlocking {
        val api = FakeActions()
        val tool = TestTools(api) { _, operation, fields, _ ->
            assertEquals("delete_calendar_event", operation)
            assertTrue(fields.getValue("previous").contains("Before"))
            null
        }
        val result = JSONObject(tool.execute(ToolCall("delete", "delete_calendar_event", """{"event_id":42}"""), context))
        assertEquals("USER_DECLINED", result.getString("error"))
        assertEquals(0, api.deletions)
    }
}
