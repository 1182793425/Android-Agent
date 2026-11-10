package com.agentlab.bex.layer06_common.model

/** 只请求打开明确包名的桌面入口，不提供应用内部操作。 */
interface AppLaunchActions {
    suspend fun open(packageName: String)
    suspend fun open(packageName: String, conversation: String?, turn: String?) = open(packageName)
}
