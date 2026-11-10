package com.agentlab.bex.layer06_common.model

/** 只搜索当前用户下可见且有桌面入口的应用，不声明覆盖所有安装包。 */
data class AppSearchItem(val name: String, val packageName: String)
data class AppSearchPage(val apps: List<AppSearchItem>, val matchedCount: Int, val nextOffset: Int?)
interface AppSearchActions {
    suspend fun search(query: String, limit: Int, offset: Int): AppSearchPage
}
