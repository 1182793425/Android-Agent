package com.agentlab.bex.layer03_androidapi

import android.os.Build
import com.agentlab.bex.layer05_common.model.DeviceInfo

/** 对 Android 系统 API 的简单封装；读取这些基础信息不需要额外权限。 */
class DeviceInfoApi {
    fun readDeviceInfo(): DeviceInfo = DeviceInfo(
        manufacturer = Build.MANUFACTURER,
        model = Build.MODEL,
        androidVersion = Build.VERSION.RELEASE,
        apiLevel = Build.VERSION.SDK_INT,
    )
}
