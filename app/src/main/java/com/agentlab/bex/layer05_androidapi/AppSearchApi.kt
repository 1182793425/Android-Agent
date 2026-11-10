package com.agentlab.bex.layer05_androidapi

import android.content.Context
import android.content.Intent
import com.agentlab.bex.layer06_common.model.*
import kotlinx.coroutines.*
import java.util.Locale

/** 桌面入口查询独立于启动接口，查询与名称处理均在后台完成。 */
class AppSearchApi(context: Context) : AppSearchActions {
    private val application = context.applicationContext
    @Suppress("DEPRECATION")
    override suspend fun search(query: String, limit: Int, offset: Int): AppSearchPage = withContext(Dispatchers.IO) {
        require(query.isNotBlank() && query.length <= 128 && limit in 1..50 && offset in 0..10_000)
        val manager = application.packageManager
        val normalized = query.lowercase(Locale.ROOT)
        val items = manager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .mapNotNull { result ->
                currentCoroutineContext().ensureActive()
                val info = result.activityInfo ?: return@mapNotNull null
                if (!info.enabled || !info.exported || !info.applicationInfo.enabled) return@mapNotNull null
                val name = manager.getApplicationLabel(info.applicationInfo).toString()
                if (!name.contains(query, ignoreCase = true) && !info.packageName.contains(query, ignoreCase = true)) return@mapNotNull null
                AppSearchItem(name, info.packageName)
            }.distinctBy { it.packageName }
            .sortedWith(compareBy<AppSearchItem> {
                val name = it.name.lowercase(Locale.ROOT)
                val pkg = it.packageName.lowercase(Locale.ROOT)
                when { name == normalized || pkg == normalized -> 0; name.startsWith(normalized) || pkg.startsWith(normalized) -> 1; else -> 2 }
            }.thenBy { it.name.lowercase(Locale.ROOT) }.thenBy { it.packageName })
        val page = items.drop(offset).take(limit)
        AppSearchPage(page, items.size, (offset + page.size).takeIf { it < items.size })
    }
}
