package com.agentlab.bex.layer05_androidapi.notifications

import androidx.core.app.NotificationCompat

/** 适配器只准备厂商元数据，发送成功不等于已在岛上展示。 */
interface IslandAdapter {
    fun prepare(builder: NotificationCompat.Builder, title: String, text: String): String
}
