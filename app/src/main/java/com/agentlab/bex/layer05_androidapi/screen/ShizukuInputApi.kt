package com.agentlab.bex.layer05_androidapi.screen

import android.content.*
import android.content.pm.PackageManager
import android.os.*
import com.agentlab.bex.layer06_common.model.ScreenAction
import kotlinx.coroutines.*
import org.json.JSONObject
import rikka.shizuku.Shizuku

/** 每次检查 Binder 和授权；权限丢失时不自动换后端重放动作。 */
class ShizukuInputApi(private val context: Context) {
    private val args =
        Shizuku.UserServiceArgs(ComponentName(context, ScreenInputService::class.java))
            .daemon(false)
            .processNameSuffix("screen_input")
            .tag("bex-screen-input")
            .version(1)

    fun status(): String =
        JSONObject()
            .put("running", Shizuku.pingBinder())
            .put("authorized", authorized())
            .put("uid", if (authorized()) runCatching { Shizuku.getUid() }.getOrDefault(-1) else -1)
            .toString()

    private fun authorized() =
        runCatching {
                Shizuku.pingBinder() &&
                    !Shizuku.isPreV11() &&
                    Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }
            .getOrDefault(false)

    suspend fun authorize(): String =
        withContext(Dispatchers.Main.immediate) {
            check(Shizuku.pingBinder() && !Shizuku.isPreV11()) { "SHIZUKU_UNAVAILABLE" }
            if (!authorized()) {
                val allowed =
                    withTimeoutOrNull(120_000) {
                        suspendCancellableCoroutine<Boolean> { continuation ->
                            val code = (System.nanoTime() and 0xffff).toInt()
                            lateinit var listener: Shizuku.OnRequestPermissionResultListener
                            listener =
                                Shizuku.OnRequestPermissionResultListener { request, grant ->
                                    if (request == code) {
                                        Shizuku.removeRequestPermissionResultListener(listener)
                                        if (continuation.isActive)
                                            continuation.resumeWith(
                                                Result.success(
                                                    grant == PackageManager.PERMISSION_GRANTED
                                                )
                                            )
                                    }
                                }
                            Shizuku.addRequestPermissionResultListener(listener)
                            continuation.invokeOnCancellation {
                                Shizuku.removeRequestPermissionResultListener(listener)
                            }
                            try {
                                if (continuation.isActive) Shizuku.requestPermission(code)
                            } catch (e: Exception) {
                                Shizuku.removeRequestPermissionResultListener(listener)
                                if (continuation.isActive)
                                    continuation.resumeWith(Result.failure(e))
                            }
                        }
                    } == true
                check(allowed && authorized()) { "SHIZUKU_PERMISSION_REQUIRED" }
            }
            status()
        }

    suspend fun input(action: ScreenAction, beforeDispatch: () -> Unit): String =
        withContext(Dispatchers.Main.immediate) {
            check(authorized()) { "SHIZUKU_UNAVAILABLE_OR_REVOKED" }
            var connection: ServiceConnection? = null
            try {
                val binder =
                    withTimeoutOrNull(5_000) {
                        suspendCancellableCoroutine<IBinder> { continuation ->
                            val callback =
                                object : ServiceConnection {
                                    override fun onServiceConnected(
                                        name: ComponentName,
                                        service: IBinder,
                                    ) {
                                        if (continuation.isActive)
                                            continuation.resumeWith(Result.success(service))
                                        else
                                            runCatching {
                                                Shizuku.unbindUserService(args, this, true)
                                            }
                                    }

                                    override fun onServiceDisconnected(name: ComponentName) {
                                        if (continuation.isActive)
                                            continuation.resumeWith(
                                                Result.failure(
                                                    IllegalStateException("SHIZUKU_DISCONNECTED")
                                                )
                                            )
                                    }
                                }
                            connection = callback
                            continuation.invokeOnCancellation {
                                runCatching { Shizuku.unbindUserService(args, callback, true) }
                            }
                            try {
                                if (continuation.isActive) Shizuku.bindUserService(args, callback)
                            } catch (e: Exception) {
                                if (continuation.isActive)
                                    continuation.resumeWith(Result.failure(e))
                            }
                        }
                    }
                checkNotNull(binder) { "SHIZUKU_BIND_TIMEOUT" }
                currentCoroutineContext().ensureActive()
                beforeDispatch()
                withContext(Dispatchers.IO) {
                    val data = Parcel.obtain()
                    val reply = Parcel.obtain()
                    try {
                        data.writeInterfaceToken("com.agentlab.bex.screen.input")
                        val code =
                            when (action.kind) {
                                "tap" -> {
                                    data.writeInt(action.x)
                                    data.writeInt(action.y)
                                    2
                                }
                                "swipe" -> {
                                    data.writeInt(action.x)
                                    data.writeInt(action.y)
                                    data.writeInt(action.endX)
                                    data.writeInt(action.endY)
                                    3
                                }
                                "back" -> 4
                                else -> error("SHIZUKU_ACTION_UNSUPPORTED")
                            }
                        currentCoroutineContext().ensureActive()
                        check(binder.transact(code, data, reply, 0)) { "SHIZUKU_TRANSACT_FAILED" }
                        reply.readException()
                        check(reply.readInt() == 1) { "INPUT_FAILED_OR_UNKNOWN" }
                    } finally {
                        data.recycle()
                        reply.recycle()
                    }
                }
                JSONObject()
                    .put("accepted", true)
                    .put("verified", false)
                    .put("backend", "shizuku")
                    .toString()
            } finally {
                connection?.let { runCatching { Shizuku.unbindUserService(args, it, true) } }
            }
        }
}
