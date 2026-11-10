package com.agentlab.bex.layer05_androidapi.screen

import android.os.Binder
import android.os.Parcel
import java.util.concurrent.TimeUnit

/** Shizuku 用户进程只接受固定的输入动作，没有字符串命令或交互 Shell 入口。 */
@androidx.annotation.Keep
class ScreenInputService : Binder() {
    override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
        if (code == 16777115) {
            kotlin.system.exitProcess(0)
        }
        if (code !in 1..4) return super.onTransact(code, data, reply, flags)
        data.enforceInterface("com.agentlab.bex.screen.input")
        if (code == 1) {
            reply?.writeNoException()
            reply?.writeInt(android.os.Process.myUid())
            return true
        }
        val args =
            when (code) {
                2 -> listOf("tap", data.readInt().bounded(), data.readInt().bounded())
                3 ->
                    listOf(
                        "swipe",
                        data.readInt().bounded(),
                        data.readInt().bounded(),
                        data.readInt().bounded(),
                        data.readInt().bounded(),
                        "350",
                    )
                else -> listOf("keyevent", "4")
            }
        val process =
            ProcessBuilder(listOf("/system/bin/input") + args)
                .redirectOutput(java.io.File("/dev/null"))
                .redirectError(java.io.File("/dev/null"))
                .start()
        try {
            check(process.waitFor(3, TimeUnit.SECONDS) && process.exitValue() == 0) {
                "INPUT_FAILED_OR_UNKNOWN"
            }
        } finally {
            process.destroy()
        }
        reply?.writeNoException()
        reply?.writeInt(1)
        return true
    }

    private fun Int.bounded(): String {
        require(this in 0..20000)
        return toString()
    }
}
