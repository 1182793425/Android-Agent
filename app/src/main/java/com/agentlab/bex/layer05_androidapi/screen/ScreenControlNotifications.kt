package com.agentlab.bex.layer05_androidapi.screen

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.agentlab.bex.R
import com.agentlab.bex.layer06_common.model.ScreenTaskState

/** 通知动作只携带当前任务令牌，外部应用不能构造导出的接收入口。 */
class ScreenControlNotifications(private val context: Context) {
    fun show(task: ScreenTaskState?) {
        val manager = context.getSystemService(NotificationManager::class.java)
        if (task == null) {
            manager.cancel("screen-control", 1)
            return
        }
        if (
            Build.VERSION.SDK_INT >= 33 &&
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) !=
                    PackageManager.PERMISSION_GRANTED
        )
            return
        manager.createNotificationChannel(
            NotificationChannel(
                "screen-control",
                context.getString(R.string.screen_access_title),
                NotificationManager.IMPORTANCE_LOW,
            )
        )
        fun action(name: String, request: Int) =
            PendingIntent.getBroadcast(
                context,
                request,
                Intent(context, ScreenControlReceiver::class.java)
                    .setAction(name)
                    .putExtra("task", task.id),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val open =
            context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                PendingIntent.getActivity(
                    context,
                    501,
                    it,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
            }
        val notification =
            NotificationCompat.Builder(context, "screen-control")
                .setSmallIcon(R.drawable.ic_lightbulb)
                .setContentTitle(context.getString(R.string.screen_access_title))
                .setContentText(context.getString(R.string.screen_controls_hint))
                .setContentIntent(open)
                .setOngoing(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .addAction(0, context.getString(R.string.screen_takeover), action("pause", 502))
                .addAction(0, context.getString(R.string.chat_stop), action("stop", 503))
                .build()
        manager.notify("screen-control", 1, notification)
    }
}

class ScreenControlReceiver : BroadcastReceiver() {
    companion object {
        var callback: ((String, String) -> Unit)? = null
    }

    override fun onReceive(context: Context, intent: Intent) {
        callback?.invoke(intent.getStringExtra("task").orEmpty(), intent.action.orEmpty())
    }
}
