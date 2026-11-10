package com.agentlab.bex.layer06_common.model

/** 一次工具调用实际经过的批准环节；只记录结论，不保存参数或凭据。 */
enum class ApprovalOutcome { APPROVED, DECLINED, AUTO_DECLINED, GRANTED, REVIEW_ALLOWED, REVIEW_DENIED }

data class ApprovalRecord(
    val operation: String,
    val outcome: ApprovalOutcome,
    /** 审查模型给出的简短理由或授权范围说明；长度受限，不含工具原文。 */
    val detail: String = "",
    val at: Long = System.currentTimeMillis(),
)
