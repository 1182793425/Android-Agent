package com.agentlab.bex.layer05_common.methods

/** 公共输入规则：去掉首尾空格，并拦截空消息。 */
object ChatInputRules {
    fun clean(text: String): String? = text.trim().takeIf(String::isNotEmpty)
}
