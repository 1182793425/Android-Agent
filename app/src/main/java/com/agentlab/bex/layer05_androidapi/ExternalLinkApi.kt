package com.agentlab.bex.layer05_androidapi

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri

/** 用户点击源代码时交给浏览器；不在应用里抓取网页或改变当前页面层级。 */
class ExternalLinkApi(private val context: Context) {
    fun openProjectSource(): Boolean = openWebPage("https://github.com/1182793425/Android-Agent")
    fun openWebPage(url: String): Boolean {
        val uri = Uri.parse(url)
        if (uri.scheme?.lowercase() !in listOf("http", "https") || uri.host.isNullOrBlank() || uri.userInfo != null) return false
        return try {
            context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            true
        } catch (_: ActivityNotFoundException) { false
        } catch (_: SecurityException) { false }
    }
}
