package com.agentlab.bex.layer06_common.model

/** 只读取发起会话工作区内的图片，返回当前模型请求的临时视觉内容。 */
interface WorkspaceVisionActions {
    suspend fun read(conversation: String, path: String): VisionFrame
}
