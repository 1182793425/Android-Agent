package com.agentlab.bex.layer05_androidapi

import android.Manifest
import android.app.Activity
import android.app.Application
import android.content.ContentValues
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.CalendarContract
import com.agentlab.bex.layer06_common.model.ConfirmationChoice
import kotlinx.coroutines.*
import java.lang.ref.WeakReference
import java.time.ZoneId

/** 仅封装日历授权、账户查询及日程 Provider 读写。 */
class CalendarApi(private val application: Application) : com.agentlab.bex.layer06_common.model.CalendarActions {
    private var foreground = WeakReference<Activity>(null)
    private var permissionOwner = WeakReference<Activity>(null)
    private var permissionRequest: (suspend () -> Boolean)? = null
    init {
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) { foreground = WeakReference(activity) }
            override fun onActivityPaused(activity: Activity) { if (foreground.get() === activity) foreground.clear() }
            override fun onActivityDestroyed(activity: Activity) {
                if (foreground.get() === activity) foreground.clear()
                if (permissionOwner.get() === activity) { permissionOwner.clear(); permissionRequest = null }
            }
            override fun onActivityCreated(activity: Activity, state: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
        })
    }

    fun bindPermissionRequest(activity: Activity, request: suspend () -> Boolean) {
        permissionOwner = WeakReference(activity)
        permissionRequest = request
    }

    override fun hasCalendarPermission() = listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        .all { application.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    override suspend fun requestCalendarPermission(): Boolean = withContext(Dispatchers.Main.immediate) {
        check(foreground.get() != null && permissionOwner.get() === foreground.get()) { "APP_NOT_FOREGROUND" }
        hasCalendarPermission() || (permissionRequest?.invoke() == true && hasCalendarPermission())
    }

    override suspend fun writableCalendars(): List<ConfirmationChoice> = withContext(Dispatchers.IO) {
        check(hasCalendarPermission()) { "CALENDAR_PERMISSION_REQUIRED" }
        buildList {
            application.contentResolver.query(CalendarContract.Calendars.CONTENT_URI,
                arrayOf(CalendarContract.Calendars._ID, CalendarContract.Calendars.CALENDAR_DISPLAY_NAME, CalendarContract.Calendars.ACCOUNT_NAME),
                "${CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL} >= ? AND ${CalendarContract.Calendars.VISIBLE} = 1",
                arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()), "${CalendarContract.Calendars._ID} ASC")?.use { cursor ->
                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    add(ConfirmationChoice(cursor.getLong(0).toString(), "${cursor.getString(1).orEmpty()} · ${cursor.getString(2).orEmpty()}"))
                }
            }
        }
    }

    override suspend fun createEvent(calendarId: Long, title: String, start: Long, end: Long, location: String, description: String): String {
        require(writableCalendars().any { it.id == calendarId.toString() }) { "CALENDAR_NOT_WRITABLE" }
        // 提交前检查取消；提交开始后完成本地写入，不自动重试。取消/超时不能证明未产生副作用。
        currentCoroutineContext().ensureActive()
        return withContext(NonCancellable + Dispatchers.IO) {
            val values = ContentValues().apply {
                put(CalendarContract.Events.CALENDAR_ID, calendarId)
                put(CalendarContract.Events.TITLE, title)
                put(CalendarContract.Events.DTSTART, start)
                put(CalendarContract.Events.DTEND, end)
                put(CalendarContract.Events.EVENT_TIMEZONE, ZoneId.systemDefault().id)
                put(CalendarContract.Events.EVENT_LOCATION, location)
                put(CalendarContract.Events.DESCRIPTION, description)
            }
            val uri = application.contentResolver.insert(CalendarContract.Events.CONTENT_URI, values)
                ?: throw IllegalStateException("CALENDAR_INSERT_FAILED")
            uri.toString()
        }
    }

    override suspend fun listCalendars(): String = withContext(Dispatchers.IO) {
        check(hasCalendarPermission()) { "CALENDAR_PERMISSION_REQUIRED" }
        val items = org.json.JSONArray()
        application.contentResolver.query(CalendarContract.Calendars.CONTENT_URI,
            arrayOf("_id", "calendar_displayName", "account_name", "calendar_access_level"), null, null, "_id ASC")?.use { cursor ->
            while (cursor.moveToNext()) {
                currentCoroutineContext().ensureActive()
                items.put(org.json.JSONObject().put("id", cursor.getLong(0)).put("name", cursor.getString(1))
                    .put("account", cursor.getString(2)).put("writable", cursor.getInt(3) >= CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR))
            }
        }
        org.json.JSONObject().put("calendars", items).toString()
    }

    override suspend fun listEvents(start: Long, end: Long, limit: Int): String = withContext(Dispatchers.IO) {
        check(hasCalendarPermission()) { "CALENDAR_PERMISSION_REQUIRED" }
        val builder = CalendarContract.Instances.CONTENT_URI.buildUpon()
        android.content.ContentUris.appendId(builder, start)
        android.content.ContentUris.appendId(builder, end)
        val items = org.json.JSONArray()
        var truncated = false
        application.contentResolver.query(builder.build(), arrayOf("event_id", "title", "begin", "end", "calendar_id", "eventLocation", "allDay"),
            null, null, "begin ASC, event_id ASC")?.use { cursor ->
            while (cursor.moveToNext()) {
                currentCoroutineContext().ensureActive()
                if (items.length() >= limit) { truncated = true; break }
                items.put(org.json.JSONObject().put("event_id", cursor.getLong(0)).put("title", cursor.getString(1))
                    .put("start_ms", cursor.getLong(2)).put("end_ms", cursor.getLong(3)).put("calendar_id", cursor.getLong(4))
                    .put("location", cursor.getString(5)).put("all_day", cursor.getInt(6) != 0))
            }
        }
        org.json.JSONObject().put("events", items).put("truncated", truncated)
            .put("message", if (truncated) "结果截断，请缩小查询时间范围。" else "查询完成。")
            .put("timezone", ZoneId.systemDefault().id).toString()
    }

    private val eventColumns = arrayOf("_id", "calendar_id", "title", "dtstart", "dtend", "eventLocation", "description", "allDay", "rrule", "rdate", "original_id", "eventTimezone", "deleted", "lastDate", "duration")

    override suspend fun getEvent(id: Long): String = withContext(Dispatchers.IO) {
        check(hasCalendarPermission()) { "CALENDAR_PERMISSION_REQUIRED" }
        application.contentResolver.query(android.content.ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, id),
            eventColumns, null, null, null)?.use { cursor ->
            require(cursor.moveToFirst()) { "EVENT_NOT_FOUND" }
            org.json.JSONObject().apply {
                eventColumns.forEachIndexed { index, key ->
                    put(key, if (cursor.isNull(index)) org.json.JSONObject.NULL else cursor.getString(index))
                }
            }.toString()
        } ?: throw IllegalStateException("EVENT_QUERY_FAILED")
    }

    private suspend fun mutateEvent(id: Long, expected: String, values: ContentValues?): Int {
        val old = org.json.JSONObject(expected)
        require(old.getLong("_id") == id)
        require(old.optInt("allDay") == 0 && old.optString("rrule").let { it.isBlank() || it == "null" } &&
            old.optString("rdate").let { it.isBlank() || it == "null" } && old.isNull("original_id") && old.optInt("deleted") == 0) {
            "UNSUPPORTED_EVENT: 暂不修改或删除全天、重复、重复例外及已删除日程"
        }
        require(writableCalendars().any { it.id == old.getLong("calendar_id").toString() }) { "CALENDAR_NOT_WRITABLE" }
        val selection = eventColumns.joinToString(" AND ") { if (old.isNull(it)) "$it IS NULL" else "$it IS ?" }
        val args = eventColumns.filterNot { old.isNull(it) }.map { old.getString(it) }.toTypedArray()
        currentCoroutineContext().ensureActive()
        return withContext(NonCancellable + Dispatchers.IO) {
            val changed = if (values == null) application.contentResolver.delete(CalendarContract.Events.CONTENT_URI, selection, args)
                else application.contentResolver.update(CalendarContract.Events.CONTENT_URI, values, selection, args)
            require(changed == 1) { "EVENT_CHANGED_OR_NOT_FOUND: 日程已变化，请重新查询并确认，未自动重试" }
            changed
        }
    }

    override suspend fun updateEvent(id: Long, expected: String, title: String, start: Long, end: Long, location: String, description: String): Int =
        mutateEvent(id, expected, ContentValues().apply {
            put(CalendarContract.Events.TITLE, title)
            put(CalendarContract.Events.DTSTART, start)
            put(CalendarContract.Events.DTEND, end)
            put(CalendarContract.Events.EVENT_LOCATION, location)
            put(CalendarContract.Events.DESCRIPTION, description)
            put(CalendarContract.Events.EVENT_TIMEZONE, ZoneId.systemDefault().id)
        })

    override suspend fun deleteEvent(id: Long, expected: String): Int = mutateEvent(id, expected, null)


}
