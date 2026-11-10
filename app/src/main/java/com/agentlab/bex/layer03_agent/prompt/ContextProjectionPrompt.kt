package com.agentlab.bex.layer03_agent.prompt

/** 只说明本轮请求的数据视图变化，不发起额外摘要模型请求。 */
object ContextProjectionPrompt {
    fun note(count: Int): String =
        "本轮有" +
            count +
            "份过期工具状态已替换为带reference的摘要，完整原文仍保存在执行记录，可按需读取。用户消息和约定未裁剪。旧界面不是当前状态；读取旧信息后，操作仍必须依据最新观察。"
}
