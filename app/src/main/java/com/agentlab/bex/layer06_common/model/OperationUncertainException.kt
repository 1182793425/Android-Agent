package com.agentlab.bex.layer06_common.model

/** 已进入外部动作阶段的异常不能误报为未执行，保留已知结果并要求先核对。 */
class OperationUncertainException(val executionResult: String?, cause: Throwable) :
    Exception("操作可能已经生效，不要自动重试，请先重新观察并核对结果。", cause)
