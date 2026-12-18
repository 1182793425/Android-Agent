package com.agentlab.bex.layer05_androidapi

import android.app.Activity
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import com.agentlab.bex.layer06_common.model.AppLaunchActions
import kotlinx.coroutines.*
import java.lang.ref.WeakReference

/** 通过前台Activity或已授权任务的无障碍服务启动公开桌面入口，不使用 Shell 或私有组件。 */
class AppLaunchApi(application: Application) : AppLaunchActions {
    private var foreground = WeakReference<Activity>(null)
    init {
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityResumed(activity: Activity) { foreground = WeakReference(activity) }
            override fun onActivityPaused(activity: Activity) { if (foreground.get() === activity) foreground.clear() }
            override fun onActivityDestroyed(activity: Activity) { if (foreground.get() === activity) foreground.clear() }
            override fun onActivityCreated(activity: Activity, state: Bundle?) {}
            override fun onActivityStarted(activity: Activity) {}
            override fun onActivityStopped(activity: Activity) {}
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) {}
        })
    }

    @Suppress("DEPRECATION")
    override suspend fun open(packageName: String) = withContext(Dispatchers.Main.immediate) {
        require(packageName.length <= 255 && packageName.matches(Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)*"))) { "INVALID_PACKAGE_NAME" }
        currentCoroutineContext().ensureActive()
        val activity = foreground.get()?.takeUnless { it.isFinishing || it.isDestroyed }
            ?: throw IllegalStateException("APP_NOT_FOREGROUND: 请返回应用后重试")
        launch(activity, packageName)
    }
    suspend fun openForScreen(packageName: String) = withContext(Dispatchers.Main.immediate) {
        val service = checkNotNull(com.agentlab.bex.layer05_androidapi.screen.ScreenAccessibilityService.active) { "ACCESSIBILITY_DISCONNECTED" }
        launch(service, packageName)
    }
    /** 屏幕任务收尾复用已有应用任务栈；不借助 Shell，也不清空表单与导航。 */
    suspend fun returnToBex(allowedForeground: Set<String>, userInitiated: Boolean = false) = withContext(Dispatchers.Main.immediate) {
        val initiator = com.agentlab.bex.layer05_androidapi.screen.ScreenAccessibilityService.active
            ?: foreground.get()?.takeUnless { it.isFinishing || it.isDestroyed }
            ?: error("RETURN_TO_BEX_NO_ACTIVE_CONTEXT")
        val service = com.agentlab.bex.layer05_androidapi.screen.ScreenAccessibilityService.active
        val root = service?.rootInActiveWindow
        try {
            val current = root?.packageName?.toString()
            val inputMethod = android.provider.Settings.Secure.getString(initiator.contentResolver,
                android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)?.substringBefore('/')
            if (current == initiator.packageName) return@withContext
            // 自动收尾不抢用户正在用的其他应用；用户主动点“返回 BEX”时不再按任务范围拦截。
            if (!userInitiated && current != null && current !in allowedForeground && current != inputMethod)
                return@withContext
        } finally {
            root?.recycle()
        }
        val intent = checkNotNull(initiator.packageManager.getLaunchIntentForPackage(initiator.packageName)) {
            "RETURN_TO_BEX_ENTRY_NOT_FOUND"
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        initiator.startActivity(intent)
    }

    @Suppress("DEPRECATION")
    private suspend fun launch(initiator: android.content.Context, packageName: String) {
        require(packageName.length in 1..255 && packageName.matches(Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)*"))) { "INVALID_PACKAGE_NAME" }
        val manager = initiator.packageManager
        val target = manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).setPackage(packageName), 0)
            .mapNotNull { it.activityInfo }.firstOrNull { it.packageName == packageName && it.enabled && it.exported && it.applicationInfo.enabled }
            ?: throw IllegalStateException("APP_NOT_VISIBLE_OR_NOT_LAUNCHABLE: 未找到可打开的应用入口")
        currentCoroutineContext().ensureActive()
        initiator.startActivity(Intent.makeMainActivity(ComponentName(target.packageName, target.name)).addFlags(if(initiator is Activity) 0 else Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
