package com.agentlab.bex.layer05_androidapi

import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.agentlab.bex.R
import com.agentlab.bex.layer05_androidapi.notifications.IslandProvider
import com.agentlab.bex.layer06_common.model.*
import java.lang.ref.WeakReference
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

/** 普通通知和灵动岛使用独立入口，未适配岛时不冒充普通通知成功。 */
class NotificationApi(private val context: Context, private val records: RecordRepository) :
    NotificationActions {
    private var foreground = WeakReference<Activity>(null)
    private var permission: (suspend () -> Boolean)? = null

    fun bind(activity: Activity, request: suspend () -> Boolean) {
        foreground = WeakReference(activity)
        permission = request
    }

    private val manager = context.getSystemService(NotificationManager::class.java)

    private fun checkPermission() {
        require(
            Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
        ) {
            "NOTIFICATION_PERMISSION_REQUIRED"
        }
        require(manager.areNotificationsEnabled()) { "NOTIFICATIONS_DISABLED" }
    }

    override suspend fun requestPermission(): String =
        withContext(Dispatchers.Main.immediate) {
            val activity = foreground.get()
            require(activity != null && activity.hasWindowFocus()) { "APP_NOT_FOREGROUND" }
            val granted = if (Build.VERSION.SDK_INT < 33) true else permission?.invoke() == true
            JSONObject().put("granted", granted && manager.areNotificationsEnabled()).toString()
        }

    override suspend fun show(
        conversation: String,
        key: String,
        title: String,
        text: String,
        island: Boolean,
    ): String =
        withContext(Dispatchers.IO) {
            checkPermission()
            require(key.length in 1..80 && title.length in 1..100 && text.length <= 2000)
            val channel = if (island) "bex_live" else "bex_messages"
            manager.createNotificationChannel(
                NotificationChannel(
                    channel,
                    context.getString(
                        if (island) R.string.notification_live_channel
                        else R.string.notification_channel
                    ),
                    NotificationManager.IMPORTANCE_DEFAULT,
                )
            )
            require(
                manager.getNotificationChannel(channel).importance !=
                    NotificationManager.IMPORTANCE_NONE
            ) {
                "NOTIFICATION_CHANNEL_DISABLED"
            }
            val intent = context.packageManager.getLaunchIntentForPackage(context.packageName)
            val builder =
                NotificationCompat.Builder(context, channel)
                    .setSmallIcon(R.drawable.ic_lightbulb)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                    .setOnlyAlertOnce(true)
                    .setAutoCancel(!island)
                    .setVisibility(Notification.VISIBILITY_PRIVATE)
            if (intent != null)
                builder.setContentIntent(
                    PendingIntent.getActivity(
                        context,
                        0,
                        intent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                )
            val delivery =
                if (island) IslandProvider.create(context).prepare(builder, title, text)
                else "normal_notification_requested"
            manager.notify("$conversation:$key", 1, builder.build())
            JSONObject().put("status", delivery).put("key", key).put("verified", false).toString()
        }

    override suspend fun dismiss(conversation: String, key: String): String =
        withContext(Dispatchers.IO) {
            manager.cancel("$conversation:$key", 1)
            JSONObject().put("dismissed", true).toString()
        }

    override suspend fun openListenerSettings(): String =
        withContext(Dispatchers.Main.immediate) {
            val activity =
                foreground.get()?.takeIf { it.hasWindowFocus() } ?: error("APP_NOT_FOREGROUND")
            activity.startActivity(
                Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            )
            JSONObject()
                .put("status", "SETTINGS_OPENED")
                .put("enabled", false)
                .put("note", "需要用户在系统设置中启用。仅从启用后收集通知，不含完整聊天历史或敏感验证码。")
                .toString()
        }

    override suspend fun captured(query: String): String =
        JSONObject()
            .put(
                "notifications",
                JSONArray().apply {
                    records
                        .list("notifications")
                        .values
                        .filter { it.contains(query, true) }
                        .takeLast(100)
                        .forEach { put(JSONObject(it)) }
                },
            )
            .put("note", "仅包含启用监听后保存的有限记录，敏感内容可能被系统隐藏，不是完整消息历史。")
            .toString()

    override suspend fun dismissCaptured(key: String): String {
        val service =
            NotificationCaptureService.active ?: error("NOTIFICATION_LISTENER_NOT_CONNECTED")
        require(service.activeNotifications.any { it.key == key }) {
            "NOTIFICATION_NO_LONGER_ACTIVE"
        }
        service.cancelNotification(key)
        return JSONObject().put("status", "DISMISS_REQUEST_SENT").put("verified", false).toString()
    }
}
