package com.agentlab.bex.layer05_androidapi.notifications

import android.app.Notification
import android.os.Build
import androidx.core.app.NotificationCompat

/** Android 16实时活动请求，系统自行决定是否提升展示。 */
class NativeIslandAdapter : IslandAdapter {
    override fun prepare(builder: NotificationCompat.Builder, title: String, text: String): String {
        require(Build.VERSION.SDK_INT >= 36) { "ISLAND_UNSUPPORTED" }
        builder
            .setStyle(NotificationCompat.ProgressStyle().setProgressIndeterminate(true))
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_PROGRESS)
            .setRequestPromotedOngoing(true)
        return "native_live_update_requested"
    }
}
