package com.agentlab.bex.layer05_androidapi.screen

import android.graphics.BitmapFactory
import android.util.Base64
import com.agentlab.bex.layer06_common.model.*

/** 只比较动作覆盖区域；全局广告刷新不构成目标变化，局部明显变化仍拒绝注入。 */
internal object ScreenTargetComparison {
    fun matches(before: VisionFrame, after: VisionFrame, action: ScreenAction): Boolean {
        if (before.sourceWidth <= 0 || before.sourceHeight <= 0 ||
            before.originX != after.originX || before.originY != after.originY ||
            before.sourceWidth != after.sourceWidth || before.sourceHeight != after.sourceHeight) return false
        fun decode(frame: VisionFrame) = Base64.decode(frame.base64, Base64.DEFAULT).let {
            BitmapFactory.decodeByteArray(it, 0, it.size)
        }
        val first = decode(before) ?: return false
        try {
            val second = decode(after) ?: return false
            try {
                if (first.width != second.width || first.height != second.height) return false
                val steps = if (action.kind == "swipe") 8 else 0
                for (step in 0..steps) {
                    val fraction = if (steps == 0) 0f else step.toFloat() / steps
                    val screenX = action.x + (action.endX - action.x) * fraction
                    val screenY = action.y + (action.endY - action.y) * fraction
                    val x = ((screenX - before.originX) * first.width / before.sourceWidth).toInt()
                    val y = ((screenY - before.originY) * first.height / before.sourceHeight).toInt()
                    if (x !in 0 until first.width || y !in 0 until first.height) return false
                    val radius = (first.width / 48).coerceAtLeast(1)
                    if (!ScreenTargetPixels.matches(first.width, first.height, x, y, radius,
                            first::getPixel, second::getPixel)) return false
                }
                return true
            } finally { second.recycle() }
        } finally { first.recycle() }
    }
}
