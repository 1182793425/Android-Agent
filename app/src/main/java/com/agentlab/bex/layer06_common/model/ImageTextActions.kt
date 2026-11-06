package com.agentlab.bex.layer06_common.model
/** 图片OCR契约，不包含PDF或文件外发。 */
interface ImageTextActions {
    suspend fun ocr(conversationId: String, path: String): String
}
