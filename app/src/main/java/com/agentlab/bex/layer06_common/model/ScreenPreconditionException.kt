package com.agentlab.bex.layer06_common.model

/** 平台在动作注入前拒绝校验，明确表示本次没有执行点击或滑动。 */
class ScreenPreconditionException(cause: Throwable) : IllegalStateException(cause.message, cause)
