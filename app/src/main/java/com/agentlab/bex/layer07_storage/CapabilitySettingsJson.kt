package com.agentlab.bex.layer07_storage

import com.agentlab.bex.layer06_common.model.*
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI

/** 能力配置使用现有设置密文保存，不另建明文凭据文件。 */
internal object CapabilitySettingsJson {
    fun read(json: JSONObject, settings: AiSettings): AiSettings {
        val web = json.optJSONObject("webSearch")
        // 旧版网页能力共用 DeepSeek 模型密钥，迁移为独立凭据以保留已有配置。
        val legacyKey = settings.profiles.firstOrNull {
            runCatching { URI(it.baseUrl).host.equals("api.deepseek.com", true) }.getOrDefault(false)
        }?.apiKey.orEmpty()
        val sourceArray = web?.optJSONArray("sources")
        val sources = if (sourceArray != null) (0 until sourceArray.length()).map { index ->
            val item = sourceArray.getJSONObject(index)
            WebSearchSource(item.getString("id"), item.getString("name"), item.getString("baseUrl"),
                item.getString("apiKey"), item.optLong("timeoutMs", 60_000), item.optBoolean("tested"), item.optString("protocolId", "deepseek_search"))
        } else (web?.optString("apiKey") ?: legacyKey).takeIf { it.isNotBlank() }?.let {
            listOf(WebSearchSource(id = "legacy-deepseek", apiKey = it))
        }.orEmpty()
        val types = json.optJSONArray("enabledCapabilityTypes")
        val configs = json.optJSONArray("capabilities") ?: JSONArray()
        return settings.copy(
            webSearch = WebSearchConfig(web?.optString("providerId", "deepseek") ?: "deepseek",
                web?.optString("apiKey") ?: legacyKey, web?.optLong("timeoutMs", 60_000) ?: 60_000,
                sources, web?.optString("selectedId")?.takeIf { id -> sources.any { it.id == id } } ?: sources.firstOrNull()?.id),
            approvalModes = json.optJSONObject("approvalModes")?.let { modes -> modes.keys().asSequence().mapNotNull { id -> runCatching { id to ApprovalMode.valueOf(modes.getString(id)) }.getOrNull() }.toMap() }.orEmpty(),
            approvalReviewers = json.optJSONObject("approvalReviewers")?.let { reviewers -> reviewers.keys().asSequence().associateWith { reviewers.optString(it) } }.orEmpty(),
            approvalGrants = json.optJSONObject("approvalGrants")?.let { grants ->
                grants.keys().asSequence().mapNotNull { id ->
                    val list = grants.optJSONArray(id) ?: return@mapNotNull null
                    id to (0 until list.length()).mapNotNull { runCatching { list.getString(it) }.getOrNull() }.filter { it.isNotBlank() }
                }.toMap()
            }.orEmpty(),
            approvalMode = runCatching { ApprovalMode.valueOf(json.optString("approvalMode", "ASK")) }.getOrDefault(ApprovalMode.ASK),
            approvalReviewerId = json.optString("approvalReviewerId").takeIf { it.isNotBlank() },
            searchAppsEnabled = json.optBoolean("searchAppsEnabled", true),
            openAppsEnabled = json.optBoolean("openAppsEnabled", true),
            alarmEnabled = json.optBoolean("alarmEnabled", true),
            calendarEnabled = json.optBoolean("calendarEnabled", true),
            commandLineEnabled = json.optBoolean("commandLineEnabled", true),
            screenSettleMs = json.optInt("screenSettleMs", 350).coerceIn(0, 8_000),
            skillCreationEnabled = json.optBoolean("skillCreationEnabled", true),
            skillDeletionEnabled = json.optBoolean("skillDeletionEnabled", true),
            enabledCapabilityTypes = if (types == null) CapabilityType.entries.toSet() else
                (0 until types.length()).mapNotNull { runCatching { CapabilityType.valueOf(types.getString(it)) }.getOrNull() }.toSet(),
            capabilities = (0 until configs.length()).map { index ->
                val item = configs.getJSONObject(index)
                val operations = item.optJSONArray("operations") ?: JSONArray()
                CapabilityConfig(id = item.getString("id"), type = CapabilityType.valueOf(item.getString("type")),
                    name = item.getString("name"), enabled = item.optBoolean("enabled"),
                    operation = item.optString("operation"), description = item.optString("description"),
                    inputSchema = item.optString("inputSchema", "{}"), endpoint = item.optString("endpoint"),
                    method = item.optString("method", "POST"), headers = item.optString("headers", "{}"),
                    skillContent = item.optString("skillContent"), timeoutMs = item.optLong("timeoutMs", 30_000),
                    operations = (0 until operations.length()).map { pos ->
                        val operation = operations.getJSONObject(pos)
                        CapabilityOperation(operation.getString("name"), operation.optString("description"), operation.getString("inputSchema"))
                    })
            },
        )
    }

    fun write(json: JSONObject, settings: AiSettings): JSONObject = json
        .put("webSearch", JSONObject().put("providerId", settings.webSearch.providerId)
             .put("apiKey", "").put("timeoutMs", settings.webSearch.timeoutMs)
            .put("selectedId", settings.webSearch.selectedId ?: "")
            .put("sources", JSONArray().apply { settings.webSearch.sources.forEach { source ->
                put(JSONObject().put("id", source.id).put("name", source.name).put("baseUrl", source.baseUrl)
                    .put("apiKey", source.apiKey).put("timeoutMs", source.timeoutMs).put("tested", source.tested).put("protocolId", source.protocolId))
            } }))
        .put("approvalModes", JSONObject(settings.approvalModes.mapValues { it.value.name }))
        .put("approvalReviewers", JSONObject(settings.approvalReviewers))
        .put("approvalGrants", JSONObject(settings.approvalGrants.mapValues { JSONArray(it.value) }))
        .put("approvalMode", settings.approvalMode.name)
        .put("approvalReviewerId", settings.approvalReviewerId ?: "")
        .put("searchAppsEnabled", settings.searchAppsEnabled)
        .put("openAppsEnabled", settings.openAppsEnabled)
        .put("alarmEnabled", settings.alarmEnabled)
        .put("calendarEnabled", settings.calendarEnabled)
        .put("commandLineEnabled", settings.commandLineEnabled)
        .put("screenSettleMs", settings.screenSettleMs)
        .put("skillCreationEnabled", settings.skillCreationEnabled)
        .put("skillDeletionEnabled", settings.skillDeletionEnabled)
        .put("enabledCapabilityTypes", JSONArray(settings.enabledCapabilityTypes.map { it.name }))
        .put("capabilities", JSONArray().apply {
            settings.capabilities.forEach { config ->
                put(JSONObject().put("id", config.id).put("type", config.type.name).put("name", config.name)
                    .put("enabled", config.enabled).put("operation", config.operation).put("description", config.description)
                    .put("inputSchema", config.inputSchema).put("endpoint", config.endpoint).put("method", config.method)
                    .put("headers", config.headers).put("skillContent", config.skillContent).put("timeoutMs", config.timeoutMs)
                    .put("operations", JSONArray().apply {
                        config.operations.forEach { operation -> put(JSONObject().put("name", operation.name)
                            .put("description", operation.description).put("inputSchema", operation.inputSchema)) }
                    }))
            }
        })
}
