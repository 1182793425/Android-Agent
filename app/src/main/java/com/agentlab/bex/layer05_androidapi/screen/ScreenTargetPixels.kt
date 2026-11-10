package com.agentlab.bex.layer05_androidapi.screen

import kotlin.math.abs

/** 比较目标邻域并容忍少量JPEG噪声，不读取或比较邻域以外的动态内容。 */
internal object ScreenTargetPixels {
    fun matches(width: Int, height: Int, x: Int, y: Int, radius: Int,
        before: (Int, Int) -> Int, after: (Int, Int) -> Int): Boolean {
        if (width <= 0 || height <= 0 || x !in 0 until width || y !in 0 until height || radius < 1) return false
        var changed = 0
        var total = 0
        for (py in (y - radius).coerceAtLeast(0)..(y + radius).coerceAtMost(height - 1) step 2)
            for (px in (x - radius).coerceAtLeast(0)..(x + radius).coerceAtMost(width - 1) step 2) {
                val a = before(px, py)
                val b = after(px, py)
                val diff = abs((a shr 16 and 255) - (b shr 16 and 255)) +
                    abs((a shr 8 and 255) - (b shr 8 and 255)) + abs((a and 255) - (b and 255))
                if (diff > 90) changed++
                total++
            }
        return changed.toFloat() / total.coerceAtLeast(1) <= 0.08f
    }
}
