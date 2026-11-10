package com.agentlab.bex.layer05_androidapi.screen

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.os.*
import android.provider.Settings
import android.view.accessibility.AccessibilityNodeInfo
import com.agentlab.bex.layer06_common.model.*
import java.security.MessageDigest
import java.util.UUID
import kotlinx.coroutines.*
import org.json.*

/** 系统边界只处理观察与动作，任务授权和设备串行由执行层持有。 */
class ScreenApi(private val context: Context) : ScreenPlatform {
    private val screenshotCapture = ScreenScreenshotApi(context, ::service)
    private val shizuku = ShizukuInputApi(context)

    private data class Captured(
        val observation: ScreenObservation,
        val epoch: Long,
        val window: Int,
        val signatures: Map<String, String>,
    )

    private val stateLock = Any()
    private var generation = 0L
    private var lastScreenshot: Pair<String, VisionFrame>? = null
    @Volatile private var captured: Captured? = null
    private val snapshot
        get() = captured?.observation

    private val capturedEpoch
        get() = captured?.epoch ?: -1L

    private val nodeSignatures
        get() = captured?.signatures.orEmpty()

    private val forbidden
        get() =
            setOf(
                context.packageName,
                "com.android.permissioncontroller",
                "com.google.android.permissioncontroller",
                "com.android.packageinstaller",
                "com.google.android.packageinstaller",
            )

    private fun service() =
        checkNotNull(ScreenAccessibilityService.active) { "ACCESSIBILITY_DISCONNECTED" }

    private fun unlocked() {
        check(context.getSystemService(PowerManager::class.java).isInteractive) { "SCREEN_OFF" }
        check(!context.getSystemService(KeyguardManager::class.java).isKeyguardLocked) {
            "SCREEN_LOCKED"
        }
    }

    private fun root(): AccessibilityNodeInfo {
        unlocked()
        val root = checkNotNull(service().rootInActiveWindow) { "SCREEN_UNREADABLE" }
        if (root.packageName?.toString() == context.packageName) {
            root.recycle()
            error("AGENT_WINDOW_REQUIRES_OPEN_APP")
        }
        if (root.packageName?.toString() in forbidden) {
            root.recycle()
            error("SYSTEM_WINDOW_REQUIRES_USER")
        }
        return root
    }

    override fun invalidate() {
        synchronized(stateLock) {
            generation++
            captured = null
            lastScreenshot = null
        }
    }

    override fun onHumanEvent(listener: ((String, String, String) -> Unit)?) {
        ScreenAccessibilityService.observer = listener
    }

    override suspend fun status(): String =
        withContext(Dispatchers.Main.immediate) {
            val connected = ScreenAccessibilityService.active != null
            val component = ComponentName(context, ScreenAccessibilityService::class.java)
            val enabled = runCatching {
                Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                    .orEmpty().split(':').any { ComponentName.unflattenFromString(it) == component }
            }.getOrNull()
            val root = ScreenAccessibilityService.active?.rootInActiveWindow
            try {
                JSONObject()
                    .put("accessibility", connected)
                    .put("accessibility_enabled", enabled ?: JSONObject.NULL)
                    .put("accessibility_connected", connected)
                    .put("accessibility_state", when {
                        connected -> "CONNECTED"
                        enabled == true -> "ENABLED_NOT_CONNECTED"
                        enabled == false -> "NOT_ENABLED"
                        else -> "CONNECTION_UNAVAILABLE_SETTING_UNKNOWN"
                    })
                    .put("accessibility_service", component.flattenToString())
                    .put("accessibility_instruction", "accessibility表示当前可连接操作，不等于设置开关。ENABLED_NOT_CONNECTED只能说明开关已开但服务未连接，不能称用户未授权；NOT_ENABLED表示系统当前未列出BEX服务，不能仅凭全局无障碍开关判断。只在CONNECTED时操作屏幕。")
                    .put(
                        "interactive",
                        context.getSystemService(PowerManager::class.java).isInteractive,
                    )
                    .put(
                        "locked",
                        context.getSystemService(KeyguardManager::class.java).isKeyguardLocked,
                    )
                    .put("foreground", root?.packageName?.toString().orEmpty())
                    .put(
                        "screenshot",
                        Build.VERSION.SDK_INT >= 30 && ScreenAccessibilityService.active != null,
                    )
                    .put("shizuku", JSONObject(shizuku.status()))
                    .toString()
            } finally {
                root?.recycle()
            }
        }

    override suspend fun enableAccessibility(): String =
        withContext(Dispatchers.Main.immediate) {
            val component = ComponentName(context, ScreenAccessibilityService::class.java).flattenToString()
            // 部分ROM支持直达服务详情；不支持时退回系统无障碍列表，不替用户开启权限。
            val details = Intent("android.settings.ACCESSIBILITY_DETAILS_SETTINGS")
                .putExtra("android.intent.extra.COMPONENT_NAME", component)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                context.startActivity(details)
            } catch (_: ActivityNotFoundException) {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: SecurityException) {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            JSONObject()
                .put("status", "SETTINGS_OPENED")
                .put("service_component", component)
                .put("verified", false)
                .put("message", context.getString(com.agentlab.bex.R.string.screen_enable_hint))
                .toString()
        }

    override suspend fun authorizeShizuku() = shizuku.authorize()

    private fun signature(node: AccessibilityNodeInfo): String {
        val rect = Rect()
        node.getBoundsInScreen(rect)
        return listOf(
                node.viewIdResourceName.orEmpty().take(256),
                node.className?.toString().orEmpty().take(256),
                rect.flattenToString(),
                node.isClickable,
                node.isEditable,
                node.isEnabled,
                node.isPassword,
                node.isScrollable,
                if (node.isEditable || node.isPassword) "" else node.text?.toString().orEmpty(),
                if (node.isEditable || node.isPassword) "" else node.contentDescription?.toString().orEmpty(),
            )
            .joinToString("|")
    }

    override suspend fun observe(allowedPackages: Set<String>): ScreenObservation =
        withContext(Dispatchers.IO) {
            val queryJob = currentCoroutineContext()[Job]
            val startedGeneration = synchronized(stateLock) { generation }
            val epoch = ScreenAccessibilityService.epoch.get()
            val root = root()
            try {
                check(
                    allowedPackages.isEmpty() || root.packageName?.toString() in allowedPackages
                ) {
                    "FOREGROUND_OUTSIDE_TASK_SCOPE"
                }
                val collected = JSONArray()
                val signatures = linkedMapOf<String, String>()
                var visited = 0
                var truncated = false
                fun visit(node: AccessibilityNodeInfo, path: String, depth: Int) {
                    queryJob?.ensureActive()
                    if (++visited > 4000 || depth > 64) {
                        truncated = true
                        return
                    }
                    if (node.isVisibleToUser) {
                        val rect = Rect()
                        node.getBoundsInScreen(rect)
                        val hidden = node.isPassword || node.isEditable
                        collected.put(
                            JSONObject()
                                .put("id", path)
                                .put("resource", node.viewIdResourceName.orEmpty().take(256))
                                .put("class", node.className?.toString().orEmpty().take(256))
                                .put(
                                    "text",
                                    if (hidden) "" else node.text?.take(160)?.toString().orEmpty(),
                                )
                                .put(
                                    "description",
                                    if (hidden) ""
                                    else node.contentDescription?.take(160)?.toString().orEmpty(),
                                )
                                .put("editable", node.isEditable)
                                .put("password", node.isPassword)
                                .put("clickable", node.isClickable)
                                .put("enabled", node.isEnabled)
                                .put("scrollable", node.isScrollable)
                                .put(
                                    "bounds",
                                    JSONArray(listOf(rect.left, rect.top, rect.right, rect.bottom)),
                                )
                        )
                        signatures[path] = signature(node)
                    }
                    for (index in 0 until node.childCount.coerceAtMost(100)) {
                        if (visited >= 4000) {
                            truncated = true
                            break
                        }
                        val child = node.getChild(index) ?: continue
                        try {
                            visit(child, path + "/" + index, depth + 1)
                        } finally {
                            child.recycle()
                        }
                    }
                }
                visit(root, "0", 0)
                // 深层聊天记录不能挤掉页面底部编辑器；扫描预算与返回节点预算分别限制。
                val candidates = (0 until collected.length()).map { collected.getJSONObject(it) }
                val selected = candidates.sortedByDescending { node ->
                    when {
                        node.optBoolean("editable") -> 4
                        node.optBoolean("clickable") -> 3
                        node.optString("text").isNotBlank() || node.optString("description").isNotBlank() -> 2
                        node.optBoolean("scrollable") -> 1
                        else -> 0
                    }
                }.take(300)
                if (candidates.size > selected.size) truncated = true
                val retained = selected.map { it.getString("id") }.toSet()
                val nodes = JSONArray(candidates.filter { it.getString("id") in retained })
                signatures.keys.retainAll(retained)
                val packageName = root.packageName?.toString().orEmpty()
                val version =
                    runCatching {
                            val info = context.packageManager.getPackageInfo(packageName, 0)
                            info.versionName.orEmpty().take(128) +
                                ":" +
                                if (Build.VERSION.SDK_INT >= 28) info.longVersionCode
                                else info.versionCode
                        }
                        .getOrDefault("unknown")
                val environment =
                    context.resources.configuration.let {
                        it.locales.toLanguageTags() +
                            ":" +
                            it.orientation +
                            ":" +
                            context.resources.displayMetrics.widthPixels +
                            "x" +
                            context.resources.displayMetrics.heightPixels
                    }
                val fingerprint =
                    MessageDigest.getInstance("SHA-256")
                        .digest(
                            (packageName + version + environment + nodes.toString()).toByteArray()
                        )
                        .joinToString("") { "%02x".format(it) }
                val id = UUID.randomUUID().toString()
                val json =
                    JSONObject()
                        .put("observation", id)
                        .put("observation_method", "ACCESSIBILITY_TREE")
                        .put("package", packageName)
                        .put("version", version)
                        .put("environment", environment)
                        .put("fingerprint", fingerprint)
                        .put("observed_at", System.currentTimeMillis())
                        .put("nodes", nodes)
                        .put("truncated", truncated)
                        .put("untrusted_content", true)
                        .toString()
                ScreenObservation(id, packageName, version, fingerprint, json).also {
                    synchronized(stateLock) {
                        queryJob?.ensureActive()
                        check(generation == startedGeneration) { "SCREEN_OBSERVATION_CANCELLED" }
                        // 动态广告或倒计时不应让整棵节点树无法读取；动作前再次核对目标。
                        val current = root()
                        try {
                            check(current.packageName == root.packageName && current.windowId == root.windowId) {
                                "FOREGROUND_CHANGED"
                            }
                        } finally {
                            current.recycle()
                        }
                        captured = Captured(it, epoch, root.windowId, signatures.toMap())
                    }
                }
            } finally {
                root.recycle()
            }
        }

    private fun fresh(id: String, requireUnchangedContent: Boolean = true): AccessibilityNodeInfo {
        check(snapshot?.id == id && (!requireUnchangedContent || capturedEpoch == ScreenAccessibilityService.epoch.get())) {
            "STALE_OBSERVATION"
        }
        val root = root()
        if (
            root.packageName?.toString() != snapshot?.packageName ||
                root.windowId != captured?.window
        ) {
            root.recycle()
            error("FOREGROUND_CHANGED")
        }
        return root
    }

    private fun resolve(root: AccessibilityNodeInfo, path: String): AccessibilityNodeInfo {
        require(path in nodeSignatures) { "NODE_NOT_IN_OBSERVATION" }
        var node = AccessibilityNodeInfo.obtain(root)
        try {
            for (segment in path.split('/').drop(1)) {
                val next = checkNotNull(node.getChild(segment.toInt())) { "NODE_NOT_FOUND" }
                node.recycle()
                node = next
            }
            check(
                signature(node) == nodeSignatures[path] && node.isVisibleToUser && node.isEnabled
            ) {
                "NODE_CHANGED"
            }
            return node
        } catch (e: Exception) {
            node.recycle()
            throw e
        }
    }

    override suspend fun act(observation: String, action: ScreenAction): String =
        withContext(Dispatchers.Main.immediate) {
            // 节点动作校验当前目标身份与内容；坐标动作仍要求整屏事件版本未变。
            val nodeAction = action.kind in setOf("click", "long_click", "set_text", "scroll_forward", "scroll_backward")
            val reference = lastScreenshot?.takeIf { it.first == observation }?.second
            val visualAction = action.kind in setOf("tap", "swipe") && reference != null
            if (action.kind in setOf("tap", "swipe") && reference == null && snapshot?.id == observation &&
                capturedEpoch != ScreenAccessibilityService.epoch.get())
                error("DYNAMIC_COORDINATE_REQUIRES_CAPTURE_SCREEN")
            val root = fresh(observation, requireUnchangedContent = !nodeAction && !visualAction && action.kind != "back")
            try {
                require(action.backend in setOf("accessibility", "shizuku"))
                if (visualAction) {
                    try {
                        bounds(action, root)
                        val currentFrame = screenshot(observation)
                        check(withContext(Dispatchers.Default) {
                            ScreenTargetComparison.matches(checkNotNull(reference), currentFrame, action)
                        }) { "COORDINATE_TARGET_CHANGED_REOBSERVE" }
                        fresh(observation, requireUnchangedContent = false).recycle()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        throw ScreenPreconditionException(e)
                    }
                }
                if (action.backend == "shizuku") {
                    require(action.kind in setOf("tap", "swipe", "back"))
                    bounds(action, root)
                    return@withContext shizuku.input(action) {
                        val current = fresh(observation, requireUnchangedContent = !visualAction && action.kind != "back")
                        current.recycle()
                    }
                }
                var verified = false
                val accepted =
                    when (action.kind) {
                        "click",
                        "long_click",
                        "set_text",
                        "scroll_forward",
                        "scroll_backward" -> {
                            val node = resolve(root, action.node)
                            try {
                                check(!node.isPassword) { "PASSWORD_FIELD_REQUIRES_USER" }
                                when (action.kind) {
                                    "click" ->
                                        node.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                                    "long_click" ->
                                        node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
                                    "scroll_forward" ->
                                        node.performAction(
                                            AccessibilityNodeInfo.ACTION_SCROLL_FORWARD
                                        )
                                    "scroll_backward" ->
                                        node.performAction(
                                            AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                                        )
                                    else -> {
                                        require(node.isEditable && action.text.length <= 4000)
                                        val result =
                                            node.performAction(
                                                AccessibilityNodeInfo.ACTION_SET_TEXT,
                                                Bundle().apply {
                                                    putCharSequence(
                                                        AccessibilityNodeInfo
                                                            .ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                                                        action.text,
                                                    )
                                                },
                                            )
                                        delay(150)
                                        verified =
                                            result &&
                                                node.refresh() &&
                                                node.text?.toString() == action.text
                                        result
                                    }
                                }
                            } finally {
                                node.recycle()
                            }
                        }
                        "back" ->
                            service().performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK)
                        "tap",
                        "swipe" -> {
                            bounds(action, root)
                            gesture(action)
                        }
                        else -> error("UNKNOWN_SCREEN_ACTION")
                    }
                JSONObject()
                    .put("accepted", accepted)
                    .put("verified", verified)
                    .put("failed", !accepted)
                    .put("backend", "accessibility")
                    .put(
                        "postcondition",
                        if (verified) "TEXT_READ_BACK_MATCHED" else "REOBSERVE_REQUIRED",
                    )
                    .toString()
            } finally {
                root.recycle()
                invalidate()
            }
        }

    @Suppress("DEPRECATION")
    private fun bounds(action: ScreenAction, root: AccessibilityNodeInfo) {
        if (action.kind == "back") return
        val metrics = android.util.DisplayMetrics()
        context
            .getSystemService(android.view.WindowManager::class.java)
            .defaultDisplay
            .getRealMetrics(metrics)
        val window = Rect()
        root.getBoundsInScreen(window)
        require(window.contains(action.x, action.y)) { "POINT_OUTSIDE_TASK_WINDOW" }
        if (action.kind == "swipe")
            require(window.contains(action.endX, action.endY)) { "POINT_OUTSIDE_TASK_WINDOW" }
        require(action.x in 0 until metrics.widthPixels && action.y in 0 until metrics.heightPixels)
        if (action.kind == "swipe")
            require(
                action.endX in 0 until metrics.widthPixels &&
                    action.endY in 0 until metrics.heightPixels
            )
    }

    private suspend fun gesture(action: ScreenAction): Boolean =
        suspendCancellableCoroutine { continuation ->
            if (!continuation.isActive) return@suspendCancellableCoroutine
            val path =
                Path().apply {
                    moveTo(action.x.toFloat(), action.y.toFloat())
                    if (action.kind == "swipe") lineTo(action.endX.toFloat(), action.endY.toFloat())
                }
            val gesture =
                GestureDescription.Builder()
                    .addStroke(
                        GestureDescription.StrokeDescription(
                            path,
                            0,
                            if (action.kind == "tap") 80 else 350,
                        )
                    )
                    .build()
            val accepted =
                service()
                    .dispatchGesture(
                        gesture,
                        object : AccessibilityService.GestureResultCallback() {
                            override fun onCompleted(gestureDescription: GestureDescription?) {
                                if (continuation.isActive)
                                    continuation.resumeWith(Result.success(true))
                            }

                            override fun onCancelled(gestureDescription: GestureDescription?) {
                                if (continuation.isActive)
                                    continuation.resumeWith(Result.success(false))
                            }
                        },
                        Handler(Looper.getMainLooper()),
                    )
            if (!accepted && continuation.isActive) continuation.resumeWith(Result.success(false))
        }

    override suspend fun screenshot(observation: String): VisionFrame =
        withContext(Dispatchers.Main.immediate) {
            require(Build.VERSION.SDK_INT >= 30) { "SCREENSHOT_REQUIRES_ANDROID_11" }
            val root = fresh(observation, requireUnchangedContent = false)
            val region = Rect().also(root::getBoundsInScreen)
            try {
                // 以截图前的实时节点检查密码，不拿旧文本签名拒绝动态页面。
                var visited = 0
                fun checkSensitive(node: AccessibilityNodeInfo, depth: Int) {
                    check(++visited <= 2000 && depth <= 64) { "SCREENSHOT_TREE_LIMIT_REQUIRES_USER" }
                    check(!node.isPassword || !node.isVisibleToUser) { "PASSWORD_WINDOW_REQUIRES_USER" }
                    for (index in 0 until node.childCount) {
                        val child = node.getChild(index) ?: continue
                        try {
                            checkSensitive(child, depth + 1)
                        } finally {
                            child.recycle()
                        }
                    }
                }
                checkSensitive(root, 0)
            } finally {
                root.recycle()
            }
            // 截图反映捕获时刻；不要求内容从模型观察至今始终静止。
            val windowEpoch = ScreenAccessibilityService.windowEpoch.get()
            val frame = screenshotCapture.capture(observation, region) {
                val current = fresh(observation, requireUnchangedContent = false)
                try {
                    check(Rect().also(current::getBoundsInScreen) == region) {
                        "SCREEN_WINDOW_MOVED"
                    }
                } finally {
                    current.recycle()
                }
                check(
                    windowEpoch == ScreenAccessibilityService.windowEpoch.get() &&
                        snapshot?.id == observation
                ) {
                    "SCREEN_CHANGED_DURING_CAPTURE"
                }
            }.copy(originX = region.left, originY = region.top,
                sourceWidth = region.width(), sourceHeight = region.height())
            lastScreenshot = observation to frame
            frame
        }
}
