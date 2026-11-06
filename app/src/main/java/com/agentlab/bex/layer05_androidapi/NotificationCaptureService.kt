package com.agentlab.bex.layer05_androidapi

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.*
import org.json.JSONObject

/** 系统授权后才连接；历史加密保存且限制条数，不保存秘密可见通知。 */
class NotificationCaptureService : NotificationListenerService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onListenerConnected() {
        active = this
    }

    override fun onListenerDisconnected() {
        if (active === this) active = null
    }

    override fun onDestroy() {
        if (active === this) active = null
        scope.cancel()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (
            sbn.packageName == packageName ||
                sbn.notification.visibility == Notification.VISIBILITY_SECRET
        )
            return
        val title =
            sbn.notification.extras
                .getCharSequence(Notification.EXTRA_TITLE)
                ?.toString()
                .orEmpty()
                .take(200)
        val text =
            sbn.notification.extras
                .getCharSequence(Notification.EXTRA_TEXT)
                ?.toString()
                .orEmpty()
                .take(2000)
        if (Regex("(?i)验证码|verification|one.time|otp|password|密码").containsMatchIn(title + text))
            return
        scope.launch {
            try {
                val store =
                    (application as com.agentlab.bex.layer01_execution.BexApplication).records
                store.put(
                    "notifications",
                    sbn.key,
                    JSONObject()
                        .put("key", sbn.key)
                        .put("package", sbn.packageName)
                        .put("title", title)
                        .put("text", text)
                        .put("time", sbn.postTime)
                        .toString(),
                )
                store
                    .list("notifications")
                    .entries
                    .sortedBy { JSONObject(it.value).optLong("time") }
                    .dropLast(100)
                    .forEach { store.delete("notifications", it.key) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                com.agentlab.bex.layer06_common.model.ExecutionLog.record(
                    stage = "notification-capture",
                    outcome = "FAILED",
                    error = e,
                )
            }
        }
    }

    companion object {
        @Volatile
        var active: NotificationCaptureService? = null
            private set
    }
}
