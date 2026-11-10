package com.agentlab.bex.layer06_common.model

/** 闹钟动作契约，与其他系统能力独立。 */
interface AlarmActions {
    suspend fun createAlarm(hour: Int, minute: Int, label: String, weekdays: List<Int>)
    suspend fun getNextAlarm(): String
    suspend fun showAlarms()
    suspend fun dismissAlarm(label: String)
    suspend fun snoozeAlarm(minutes: Int)
}
