package com.agentlab.bex.layer05_androidapi.dynamic_island

/**
 * 灵动岛的形态。
 *
 * 这一层只描述「要表达什么」，不规定怎么实现；各厂商适配类按自身能力映射： 能表达的照做，表达不了的退回 [Text]，不因为形态不支持而拒绝展示整条内容。
 *
 * 形态清单来自 Android 16 Live Updates 的公开能力（[android.app.Notification.ProgressStyle] 与
 * [android.app.Notification.CallStyle]），因此只要厂商接入了原生实时活动就能渲染。
 */
sealed interface IslandStyle {

    /** 纯文本：标题 + 正文，胶囊只显示 [DynamicIslandContent.chipText]。 */
    data object Text : IslandStyle

    /** 确定进度，取值 0~100。 */
    data class Progress(val percent: Int) : IslandStyle

    /** 不确定进度：系统渲染成滚动/转圈效果，表示「在处理但无法预估剩余」。 */
    data object Indeterminate : IslandStyle

    /**
     * 分段进度：把一条进度条切成若干段，用于「解析 → 下载 → 上传」这类多阶段任务。
     *
     * @param lengths 各段相对长度，长度越大占的比例越宽。
     * @param activeIndex 当前落在第几段（0 基）；仅用于界面选色，不影响进度本身。
     * @param percent 整体百分比 0~100。
     */
    data class Segments(val lengths: List<Int>, val activeIndex: Int, val percent: Int) :
        IslandStyle

    /**
     * 带里程碑节点的进度：在进度条上标出关键节点。
     *
     * @param positions 节点位置，0~100 的百分比。
     * @param percent 当前进度 0~100。
     */
    data class Points(val positions: List<Int>, val percent: Int) : IslandStyle

    /**
     * 计时器形态。
     *
     * @param startedAtMillis 正计时的起点；给了 [countDownToMillis] 时忽略。
     * @param countDownToMillis 倒计时的目标时刻，非空即渲染为倒计时。
     */
    data class Chronometer(val startedAtMillis: Long, val countDownToMillis: Long? = null) :
        IslandStyle

    /**
     * 通话形态：系统渲染成通话卡片与通话胶囊，是实时活动里排版优先级最高的一种。
     *
     * @param caller 来电/通话对象名称。
     * @param video 是否为视频通话。
     */
    data class Call(val caller: String, val video: Boolean = false) : IslandStyle

    /** 供「只认百分比进度」的厂商取进度值；非进度形态返回 null。 */
    val percentOrNull: Int?
        get() =
            when (this) {
                is Progress -> percent
                is Segments -> percent
                is Points -> percent
                else -> null
            }
}
