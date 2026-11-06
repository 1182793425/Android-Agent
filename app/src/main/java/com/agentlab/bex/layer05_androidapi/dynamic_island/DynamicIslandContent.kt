package com.agentlab.bex.layer05_androidapi.dynamic_island

/**
 * 灵动岛展示内容。
 *
 * 各字段面向「正在进行中的任务」这一类语义，与 Android Live Updates 的通知模型保持一致： 需要标题、正文、可选的进度，以及状态栏胶囊上的极短文字。
 *
 * @param title 卡片标题，必填；为空时系统可能拒绝升级为实时活动。
 * @param text 卡片正文，一行到两行的短描述。
 * @param chipText 状态栏胶囊文字，建议 2~7 个字符；胶囊宽约 96dp，超出部分会被系统截断。
 * @param progressMax 进度上限，仅当 [progress] 非空时生效；与 [style] 二选一。
 * @param progress 当前进度；为 null 且 [style] 为 [IslandStyle.Text] 时使用纯文本样式。
 * @param style 展示形态；默认 [IslandStyle.Text]，此时若 [progress] 非空会自动按进度形态渲染。
 */
data class DynamicIslandContent(
    val title: String,
    val text: String,
    val chipText: String? = null,
    val progressMax: Int = 100,
    val progress: Int? = null,
    val style: IslandStyle = IslandStyle.Text,
) {

    /**
     * 供实现类直接使用的百分比进度；无进度时返回 null。
     *
     * 系统的进度样式只接受 0~100 的百分比，不接受自定义上限，因此在这里统一换算。
     */
    internal fun progressPercent(): Int? {
        val current = progress ?: return style.percentOrNull
        val max = progressMax.coerceAtLeast(1)
        return (current.toLong() * PROGRESS_FULL_PERCENT / max)
            .toInt()
            .coerceIn(0, PROGRESS_FULL_PERCENT)
    }

    /**
     * 实际参与渲染的形态。
     *
     * 保留「只填 progress 不填 style」的旧用法：此时按确定进度渲染，调用方不必同时改两处。
     */
    internal fun resolvedStyle(): IslandStyle {
        if (style != IslandStyle.Text) return style
        val percent = progressPercent() ?: return IslandStyle.Text
        return IslandStyle.Progress(percent)
    }

    private companion object {
        const val PROGRESS_FULL_PERCENT = 100
    }
}
