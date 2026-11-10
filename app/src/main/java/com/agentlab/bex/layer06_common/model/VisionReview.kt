package com.agentlab.bex.layer06_common.model

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 截图复核仅在内存保留；独立限制图片数量与字符预算，不进入数据库或后续历史请求。 */
data class VisionReview(val callId: String, val imageKey: String, val response: String = "", val failure: String? = null)
object VisionReviewCache {
    private val mutable = MutableStateFlow<Map<String, VisionFrame>>(emptyMap())
    val images = mutable.asStateFlow()
    @Synchronized fun put(key: String, frame: VisionFrame) {
        val next = LinkedHashMap(mutable.value)
        next.remove(key)
        next[key] = frame
        while (next.size > 8 || next.values.sumOf { it.base64.length.toLong() } > 8_000_000) next.remove(next.keys.first())
        mutable.value = next
    }
}
