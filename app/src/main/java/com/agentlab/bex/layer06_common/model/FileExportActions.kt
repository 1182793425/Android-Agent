package com.agentlab.bex.layer06_common.model
/** 文件分享契约，受理请求不等于已外发。 */
interface FileExportActions {
    suspend fun export(conversationId: String, path: String): String
}
