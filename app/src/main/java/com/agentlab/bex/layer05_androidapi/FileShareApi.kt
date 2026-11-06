package com.agentlab.bex.layer05_androidapi

import android.app.Activity
import android.content.Intent
import androidx.core.content.FileProvider
import java.lang.ref.WeakReference
import kotlinx.coroutines.*

/** 只分享应用工作区文件，权限通过单次只读URI授予目标应用。 */
class FileShareApi(private val documents: DocumentApi) :
    com.agentlab.bex.layer06_common.model.FileExportActions {
    override suspend fun export(conversationId: String, path: String): String {
        val file = documents.resolve(conversationId, path)
        require(file.isFile)
        share(file)
        return org.json
            .JSONObject()
            .put("status", "SHARE_SHEET_REQUESTED")
            .put("verified", false)
            .toString()
    }

    private var foreground = WeakReference<Activity>(null)

    fun bind(activity: Activity) {
        foreground = WeakReference(activity)
    }

    suspend fun share(file: java.io.File) =
        withContext(Dispatchers.Main.immediate) {
            val activity =
                foreground.get()?.takeUnless {
                    it.isFinishing || it.isDestroyed || !it.hasWindowFocus()
                } ?: error("APP_NOT_FOREGROUND")
            val uri = FileProvider.getUriForFile(activity, activity.packageName + ".files", file)
            activity.startActivity(
                Intent.createChooser(
                    Intent(Intent.ACTION_SEND)
                        .setType("application/octet-stream")
                        .putExtra(Intent.EXTRA_STREAM, uri)
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION),
                    null,
                )
            )
        }
}
