package com.agentlab.bex.layer05_androidapi

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import androidx.core.location.LocationManagerCompat
import androidx.core.os.CancellationSignal
import com.agentlab.bex.layer06_common.model.LocationActions
import java.lang.ref.WeakReference
import kotlinx.coroutines.*
import org.json.JSONObject

/** 使用系统位置提供器，不依赖 Google 服务，不申请后台定位。 */
class LocationApi(private val context: Context) : LocationActions {
    private var owner = WeakReference<Activity>(null)
    private var permissionRequest: (suspend () -> Boolean)? = null

    fun bind(activity: Activity, request: suspend () -> Boolean) {
        owner = WeakReference(activity)
        permissionRequest = request
    }

    fun unbind(activity: Activity) {
        if (owner.get() === activity) {
            owner.clear()
            permissionRequest = null
        }
    }

    private fun permitted() =
        context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    override suspend fun current(): String =
        withContext(Dispatchers.Main.immediate) {
            val activity = owner.get()
            check(
                activity != null &&
                    !activity.isFinishing &&
                    !activity.isDestroyed &&
                    activity.hasWindowFocus()
            ) {
                "APP_NOT_FOREGROUND"
            }
            check(permitted() || permissionRequest?.invoke() == true) {
                "LOCATION_PERMISSION_REQUIRED"
            }
            check(permitted()) { "LOCATION_PERMISSION_REQUIRED" }
            val manager = context.getSystemService(LocationManager::class.java)
            check(LocationManagerCompat.isLocationEnabled(manager)) { "LOCATION_DISABLED" }
            val precise =
                context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
                    PackageManager.PERMISSION_GRANTED
            val providers =
                if (precise) listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)
                else listOf(LocationManager.NETWORK_PROVIDER)
            val provider =
                providers.firstOrNull {
                    manager.allProviders.contains(it) && manager.isProviderEnabled(it)
                } ?: error("LOCATION_PROVIDER_UNAVAILABLE")
            val location =
                withTimeoutOrNull(20_000) {
                    suspendCancellableCoroutine<android.location.Location> { continuation ->
                        val signal = CancellationSignal()
                        continuation.invokeOnCancellation { signal.cancel() }
                        try {
                            LocationManagerCompat.getCurrentLocation(
                                manager,
                                provider,
                                signal,
                                androidx.core.content.ContextCompat.getMainExecutor(context),
                            ) { result ->
                                if (continuation.isActive) {
                                    if (result != null)
                                        continuation.resumeWith(Result.success(result))
                                    else
                                        continuation.resumeWith(
                                            Result.failure(
                                                IllegalStateException("LOCATION_UNAVAILABLE")
                                            )
                                        )
                                }
                            }
                        } catch (e: Exception) {
                            if (continuation.isActive) continuation.resumeWith(Result.failure(e))
                        }
                    }
                }
            checkNotNull(location) { "LOCATION_TIMEOUT" }
            val ageMillis = ((android.os.SystemClock.elapsedRealtimeNanos() -
                location.elapsedRealtimeNanos) / 1_000_000).coerceAtLeast(0)
            check(location.latitude.isFinite() && location.latitude in -90.0..90.0 &&
                location.longitude.isFinite() && location.longitude in -180.0..180.0) { "LOCATION_INVALID" }
            check(ageMillis <= 120_000) { "LOCATION_STALE" }
            JSONObject()
                .put("location_acquired", true)
                .put("route_verified", false)
                .put("instruction", "本次定位已取得；坐标不是地图地址、公交路线或耗时结果。继续用户要求的地图操作并读取实际路线；后续模型或地图失败不能改称定位失败，也不要凭坐标编造路线。")
                .put("latitude", location.latitude)
                .put("longitude", location.longitude)
                .put(
                    "accuracy_meters",
                    if (location.hasAccuracy() && location.accuracy.isFinite() && location.accuracy >= 0)
                        location.accuracy else JSONObject.NULL,
                )
                .put("measured_at_utc_ms", location.time)
                .put(
                    "age_ms",
                    ageMillis,
                )
                .put("precise_permission", precise)
                .put("coordinate_system", "WGS84")
                .put("provider", location.provider)
                .toString()
        }
}
