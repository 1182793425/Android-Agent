package com.agentlab.bex.layer05_androidapi.notifications

import android.content.Context
import android.os.Build

/** 厂商选择集中在此，不进入通知工具或Agent Loop。 */
object IslandProvider {
    fun create(context: Context): IslandAdapter {
        val identity = (Build.MANUFACTURER + " " + Build.BRAND).lowercase()
        if (listOf("xiaomi", "redmi", "poco").any { identity.contains(it) })
            return HyperOsIslandAdapter(context)
        return NativeIslandAdapter()
    }
}
