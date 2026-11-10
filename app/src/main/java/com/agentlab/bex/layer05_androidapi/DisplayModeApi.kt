package com.agentlab.bex.layer05_androidapi

import android.app.UiModeManager
import android.content.Context
import android.os.Build
import com.agentlab.bex.layer06_common.model.UiThemeMode

/** Android 12 起同步应用级模式，使下次系统启动屏也使用对应颜色，不修改手机设置。 */
class DisplayModeApi(private val context: Context) {
    private var applied: UiThemeMode? = null
    fun apply(mode: UiThemeMode) {
        if (Build.VERSION.SDK_INT < 31 || applied == mode) return
        val manager = context.getSystemService(UiModeManager::class.java) ?: return
        // 应用级 AUTO 清除 night 覆盖；系统根据手机当前配置选择资源。
        val value = when (mode) {
            UiThemeMode.SYSTEM -> UiModeManager.MODE_NIGHT_AUTO
            UiThemeMode.LIGHT -> UiModeManager.MODE_NIGHT_NO
            UiThemeMode.DARK -> UiModeManager.MODE_NIGHT_YES
        }
        if (runCatching { manager.setApplicationNightMode(value) }.isSuccess) applied = mode
    }
}
