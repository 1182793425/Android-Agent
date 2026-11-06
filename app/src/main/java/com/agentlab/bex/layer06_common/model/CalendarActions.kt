package com.agentlab.bex.layer06_common.model

/** 日历动作契约，与其他系统能力独立。 */
interface CalendarActions {
    fun hasCalendarPermission(): Boolean
    suspend fun requestCalendarPermission(): Boolean
    suspend fun writableCalendars(): List<ConfirmationChoice>
    suspend fun createEvent(calendarId: Long, title: String, start: Long, end: Long, location: String, description: String): String
    suspend fun listCalendars(): String
    suspend fun listEvents(start: Long, end: Long, limit: Int): String
    suspend fun getEvent(id: Long): String
    suspend fun updateEvent(id: Long, expected: String, title: String, start: Long, end: Long, location: String, description: String): Int
    suspend fun deleteEvent(id: Long, expected: String): Int
}
