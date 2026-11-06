package com.agentlab.bex.layer05_androidapi.notifications

import android.content.Context
import androidx.core.app.NotificationCompat
import com.agentlab.bex.layer05_androidapi.dynamic_island.DynamicIslandContent
import com.agentlab.bex.layer05_androidapi.dynamic_island_vendor.HyperOsFocusProtocol

/** 复用ATA已验证过结构的焦点通知协议；缺少开放平台配置时明确失败。 */
class HyperOsIslandAdapter(private val context: Context) : IslandAdapter {
    override fun prepare(builder: NotificationCompat.Builder, title: String, text: String): String {
        require(
            HyperOsFocusProtocol.protocolVersion(context) >=
                HyperOsFocusProtocol.ISLAND_MIN_PROTOCOL
        ) {
            "HYPEROS_ISLAND_UNSUPPORTED"
        }
        require(!HyperOsFocusProtocol.readAppId(context).isNullOrBlank()) {
            "HYPEROS_APP_ID_REQUIRED"
        }
        val extras =
            android.os.Bundle().apply {
                putString(
                    HyperOsFocusProtocol.KEY_PARAM,
                    HyperOsFocusProtocol.buildParams(DynamicIslandContent(title, text)),
                )
                putBundle(HyperOsFocusProtocol.KEY_PICS, HyperOsFocusProtocol.buildPics(context))
            }
        builder.setOngoing(true).addExtras(extras)
        return "hyperos_focus_requested"
    }
}
