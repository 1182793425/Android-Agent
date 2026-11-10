package com.agentlab.bex.layer05_androidapi

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.os.Bundle
import android.provider.AlarmClock
import kotlinx.coroutines.*
import java.lang.ref.WeakReference
import java.time.ZoneId

/** 仅封装系统闹钟接口，不接触日历权限或日程数据。 */
class AlarmApi(private val application: Application) : com.agentlab.bex.layer06_common.model.AlarmActions {
    private var foreground = WeakReference<Activity>(null)
    init {
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) { foreground = WeakReference(activity) }
            override fun onActivityPaused(activity: Activity) { if (foreground.get() === activity) foreground.clear() }
            override fun onActivityDestroyed(activity: Activity) {
                if (foreground.get() === activity) foreground.clear()
            }
            override fun onActivityCreated(activity: Activity, state: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
        })
    }

    override suspend fun createAlarm(hour: Int, minute: Int, label: String, weekdays: List<Int>) = withContext(Dispatchers.Main.immediate) {
        currentCoroutineContext().ensureActive()
        val activity = foreground.get()?.takeUnless { it.isFinishing || it.isDestroyed }
            ?: throw IllegalStateException("APP_NOT_FOREGROUND")
        activity.startActivity(Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, minute)
            putExtra(AlarmClock.EXTRA_MESSAGE, label)
            putExtra(AlarmClock.EXTRA_SKIP_UI, true)
            if (weekdays.isNotEmpty()) putIntegerArrayListExtra(AlarmClock.EXTRA_DAYS, ArrayList(weekdays.map { it % 7 + 1 }))
        })
    }

    override suspend fun getNextAlarm(): String = withContext(Dispatchers.Main.immediate) {
        val next = application.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock
        org.json.JSONObject().put("trigger_time_ms", next?.triggerTime ?: org.json.JSONObject.NULL)
            .put("full_list_available", false).put("timezone", ZoneId.systemDefault().id)
            .put("message", "仅能读取系统公开的下一次闹钟时间，不能读取所有闹钟或据此判断列表为空。").toString()
    }

    private suspend fun alarmAction(intent: Intent) = withContext(Dispatchers.Main.immediate) {
        currentCoroutineContext().ensureActive()
        val activity = foreground.get()?.takeUnless { it.isFinishing || it.isDestroyed } ?: throw IllegalStateException("APP_NOT_FOREGROUND")
        activity.startActivity(intent)
    }
    override suspend fun showAlarms() = alarmAction(Intent(AlarmClock.ACTION_SHOW_ALARMS))
    override suspend fun dismissAlarm(label: String) = alarmAction(Intent(AlarmClock.ACTION_DISMISS_ALARM).apply {
        putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE, AlarmClock.ALARM_SEARCH_MODE_LABEL)
        putExtra(AlarmClock.EXTRA_MESSAGE, label)
        putExtra(AlarmClock.EXTRA_SKIP_UI, true)
    })
    override suspend fun snoozeAlarm(minutes: Int) = alarmAction(Intent(AlarmClock.ACTION_SNOOZE_ALARM).apply {
        putExtra(AlarmClock.EXTRA_ALARM_SNOOZE_DURATION, minutes)
    })

}
