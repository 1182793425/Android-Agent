package com.agentlab.bex.layer06_common.model
/** PDF文本提取契约，不包含图片或文件外发。 */
interface PdfTextActions {
    suspend fun pdf(conversationId: String, path: String, startPage: Int, pages: Int): String
}
