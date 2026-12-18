package com.agentlab.bex.layer06_common.model

/** 图片只用于当前请求，不进入聊天数据库、日志和经验记录。 */
data class VisionFrame(val mime: String, val base64: String, val description: String,
    val sourceCallId: String? = null, val originX: Int = 0, val originY: Int = 0,
    val sourceWidth: Int = 0, val sourceHeight: Int = 0) {
    init {
        require(
            mime in setOf("image/jpeg", "image/png") &&
                base64.length in 1..4_000_000 &&
                description.length <= 512
        )
    }
}

data class ScreenObservation(
    val id: String,
    val packageName: String,
    val version: String,
    val fingerprint: String,
    val json: String,
)

data class ScreenAction(
    val kind: String,
    val node: String = "",
    val text: String = "",
    val x: Int = 0,
    val y: Int = 0,
    val endX: Int = 0,
    val endY: Int = 0,
    val backend: String = "accessibility",
)

interface ScreenPlatform {
    suspend fun status(): String

    suspend fun enableAccessibility(): String

    suspend fun authorizeShizuku(): String

    suspend fun observe(allowedPackages: Set<String> = emptySet()): ScreenObservation

    suspend fun act(observation: String, action: ScreenAction): String

    suspend fun screenshot(observation: String): VisionFrame

    fun invalidate()

    fun onHumanEvent(listener: ((String, String, String) -> Unit)?)
}

/** 模型能力只面向此契约，设备占用、审计与经验由执行层协调。 */
interface ScreenActions {
    suspend fun assertOwner(conversation: String, turn: String)

    suspend fun status(): String

    suspend fun enableAccessibility(): String

    suspend fun authorizeShizuku(): String

    suspend fun begin(
        conversation: String,
        turn: String,
        goal: String,
        packages: String,
        learn: Boolean,
    ): String

    suspend fun extendScope(conversation: String, packages: String): String

    suspend fun observe(conversation: String): String

    suspend fun act(conversation: String, observation: String, action: ScreenAction): String

    suspend fun screenshot(conversation: String, observation: String): VisionFrame

    suspend fun waitFor(
        conversation: String,
        observation: String,
        text: String,
        timeout: Long,
        actionable: Boolean = false,
    ): String

    suspend fun handoff(conversation: String, reason: String): String

    suspend fun finish(conversation: String, summary: String): String

    suspend fun useExperience(conversation: String, id: String): String

    suspend fun experiences(packageName: String, query: String): String
}

enum class ScreenTaskPhase {
    RUNNING,
    PAUSED,
    AWAITING_CONFIRMATION,
    COMPLETED,
    INTERRUPTED,
}

data class ScreenTaskState(
    val id: String,
    val conversation: String,
    val goal: String,
    val packages: Set<String>,
    val learn: Boolean,
    val phase: ScreenTaskPhase = ScreenTaskPhase.RUNNING,
    val demonstrationSuspended: Boolean = false,
    val steps: Int = 0,
    val startedAt: Long = System.currentTimeMillis(),
    /** 当前步骤的展示键，只驱动浮层胶囊文字，不写数据库也不参与审计。 */
    val step: String = "",
)

/** 屏幕任务收尾时给用户的浮层结果；正文是模型最终答复的节选。 */
data class ScreenResultNotice(
    val conversation: String,
    val taskId: String,
    val succeeded: Boolean,
    val summary: String,
)

/** 将真实发起轮次随协程传入执行层，等待锁或IO后仍能重新核对归属。 */
class DeviceCallIdentity(val conversation: String, val turn: String) :
    kotlin.coroutines.AbstractCoroutineContextElement(Key) {
    companion object Key : kotlin.coroutines.CoroutineContext.Key<DeviceCallIdentity>
}
