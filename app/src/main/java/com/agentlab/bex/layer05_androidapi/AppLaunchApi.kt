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
