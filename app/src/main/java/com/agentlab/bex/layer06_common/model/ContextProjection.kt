package com.agentlab.bex.layer06_common.model

/** 可被更新状态替代的工具数据；只改变模型请求视图，完整执行记录保持原样。 */
data class ContextProjection(val reference: String, val group: String, val preview: String) {
    init {
        require(
            reference.matches(Regex("[a-zA-Z0-9_-]{1,80}")) &&
                group.matches(Regex("[a-zA-Z0-9_-]{1,80}")) &&
                preview.length <= 2048
        )
    }
}
