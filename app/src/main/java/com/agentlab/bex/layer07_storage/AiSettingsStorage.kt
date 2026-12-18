package com.agentlab.bex.layer07_storage

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.agentlab.bex.layer06_common.model.*
import org.json.JSONObject
import com.agentlab.bex.layer06_common.model.ThinkingEffort
import com.agentlab.bex.layer06_common.model.UiLanguage
import org.json.JSONArray
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** API Key 使用 Android Keystore 的不可导出密钥加密，不写入日志或会话数据库。 */
class AiSettingsStorage(context: Context) {
    private val prefs = context.getSharedPreferences("ai_settings", Context.MODE_PRIVATE)
    /** 启动前只读非敏感的主题标识，不在主线程解密模型凭据。 */
    fun startupThemeMode(): UiThemeMode = runCatching {
        UiThemeMode.valueOf(prefs.getString("theme_mode", "SYSTEM") ?: "SYSTEM")
    }.getOrDefault(UiThemeMode.SYSTEM)
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("bex_ai_key", null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("bex_ai_key", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    private fun decrypt(value: String, iv: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
        return String(cipher.doFinal(Base64.decode(value, Base64.NO_WRAP)), Charsets.UTF_8)
    }
    fun load(): AiSettings {
        prefs.getString("settings_v2", null)?.let { encrypted ->
            val json = JSONObject(decrypt(encrypted, prefs.getString("settings_v2_iv", "") ?: ""))
            val array = json.optJSONArray("profiles") ?: JSONArray()
            val profiles = (0 until array.length()).map { index ->
                val item = array.getJSONObject(index)
                ModelProfile(item.getString("id"), item.getString("name"), item.getString("provider"),
                    item.getString("baseUrl"), item.getString("apiKey"), item.getString("model"),
                    ReasoningDialect.valueOf(item.getString("dialect")), ReasoningSupport.valueOf(item.getString("reasoning")),
                    CapabilitySource.valueOf(item.getString("capabilitySource")),
                    item.optJSONArray("thinkingEfforts")?.let { levels ->
                        (0 until levels.length()).mapNotNull { runCatching { ThinkingEffort.valueOf(levels.getString(it)) }.getOrNull() }
                    }, item.optBoolean("explicitOff", false),
                    runCatching { ConversationProtocol.valueOf(item.optString("protocol", "OPENAI_CHAT_COMPLETIONS")) }
                        .getOrDefault(ConversationProtocol.OPENAI_CHAT_COMPLETIONS),
                    item.optString("anthropicVersion", "2023-06-01"), item.optString("logoKey"), item.optString("reasoningOn"), item.optString("reasoningOff"))
            }
            val appearance = json.optJSONObject("appearance") ?: JSONObject()
            return seeded(CapabilitySettingsJson.read(json, AiSettings(language = UiLanguage.valueOf(json.optString("language", "CN")),
                themeMode = runCatching { UiThemeMode.valueOf(json.optString("themeMode", "SYSTEM")) }.getOrDefault(UiThemeMode.SYSTEM),
                thinking = ThinkingEffort.valueOf(json.optString("thinking", "OFF")),
                appearance = appearance.keys().asSequence().associateWith { appearance.getDouble(it).toFloat() },
                catalogs = loadCatalogs(json, profiles),
                webSearchAndReadEnabled = json.optBoolean("webSearchAndReadEnabled", false))
                .selectProfile(profiles, json.optString("selectedProfileId"))))
        }
        val secret = prefs.getString("secret", null)?.let {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(prefs.getString("iv", ""), Base64.NO_WRAP)))
            String(cipher.doFinal(Base64.decode(it, Base64.NO_WRAP)), Charsets.UTF_8)
        } ?: ""
        val model = prefs.getString("model", "deepseek-flash") ?: "deepseek-flash"
        val array = JSONArray(prefs.getString("models", "[]"))
        val models = (0 until array.length()).map { array.getString(it) }.ifEmpty { listOf(model) }
        val thinking = runCatching { ThinkingEffort.valueOf(prefs.getString("thinking", "OFF") ?: "OFF") }.getOrDefault(ThinkingEffort.OFF)
        val language = runCatching { UiLanguage.valueOf(prefs.getString("language", "CN") ?: "CN") }.getOrDefault(UiLanguage.CN)
        val provider = prefs.getString("provider", "deepseek") ?: "deepseek"
        val profiles = if (secret.isBlank()) emptyList() else (listOf(model) + models).distinct().map { id ->
            ModelProfile(name = id, providerId = provider, baseUrl = "https://api.deepseek.com", apiKey = secret,
                model = id, dialect = ReasoningDialect.DEEPSEEK)
        }
        return seeded(AiSettings(thinking = thinking, language = language, themeMode = startupThemeMode())
            .selectProfile(profiles, profiles.firstOrNull()?.id))
    }
    /**
     * 首次读取设置时把内置 DeepSeek 连接与搜索来源并入用户配置，立即加密落盘并记录标记。
     * 只执行一次；之后用户改名、换 Key 或删除都不会被重新注入。
     */
    private fun seeded(settings: AiSettings): AiSettings {
        if (prefs.getBoolean("builtin_seeded", false)) return settings
        val next = BuiltInDeepSeek.seed(settings)
        val persisted = if (next == settings) true else runCatching { save(next) }.isSuccess
        // 只有成功写入才记标记；失败时下次启动再试，避免内存有密钥但磁盘没有。
        if (persisted) prefs.edit().putBoolean("builtin_seeded", true).apply()
        return next
    }
    fun save(settings: AiSettings) {
        val profiles = JSONArray()
        settings.profiles.forEach { profile ->
            profiles.put(JSONObject().put("id", profile.id).put("name", profile.name).put("provider", profile.providerId)
                .put("baseUrl", profile.baseUrl).put("apiKey", profile.apiKey).put("model", profile.model)
                .put("dialect", profile.dialect.name).put("reasoning", profile.reasoning.name)
                .put("protocol", profile.protocol.name).put("anthropicVersion", profile.anthropicVersion)
                .put("logoKey", profile.logoKey).put("reasoningOn", profile.reasoningOn).put("reasoningOff", profile.reasoningOff)
                .put("capabilitySource", profile.capabilitySource.name).put("explicitOff", profile.explicitOff).apply {
                    profile.thinkingEfforts?.let { put("thinkingEfforts", JSONArray(it.map { level -> level.name })) }
                })
        }
        val appearance = JSONObject()
        settings.appearance.forEach { (name, value) -> appearance.put(name, value) }
        val json = JSONObject().put("profiles", profiles).put("selectedProfileId", settings.selectedProfileId ?: "")
            .put("catalogs", writeCatalogs(settings.catalogs))
            .put("protocolCatalogs", true)
            .put("webSearchAndReadEnabled", settings.webSearchAndReadEnabled)
            .put("language", settings.language.name).put("thinking", settings.thinking.name).put("appearance", appearance)
            .put("themeMode", settings.themeMode.name)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = Base64.encodeToString(cipher.doFinal(CapabilitySettingsJson.write(json, settings).toString().toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        check(prefs.edit().putString("settings_v2", encrypted)
            .putString("theme_mode", settings.themeMode.name)
            .putString("settings_v2_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .remove("secret").remove("iv").commit())
    }
    /** 旧版目录未区分协议，首次读取时只迁移已保存连接对应的 Chat Completions 目录。 */
    private fun loadCatalogs(json: JSONObject, profiles: List<ModelProfile>): List<ModelCatalog> {
        val catalogs = readCatalogs(json.optJSONArray("catalogs"))
        if (json.optBoolean("protocolCatalogs")) return catalogs
        val legacyKeys = profiles.filter { it.protocol == ConversationProtocol.OPENAI_CHAT_COMPLETIONS }.associateBy { profile ->
            val identity = listOf(profile.providerId.trim(), profile.baseUrl.trim().trimEnd('/'), profile.apiKey.trim()).joinToString("\u0000")
            java.security.MessageDigest.getInstance("SHA-256").digest(identity.toByteArray(Charsets.UTF_8))
                .joinToString("") { "%02x".format(it) }
        }
        return catalogs.map { catalog -> legacyKeys[catalog.connectionKey]?.let { catalog.copy(connectionKey = it.catalogKey()) } ?: catalog }
    }

    private fun readCatalogs(array: JSONArray?): List<ModelCatalog> = if (array == null) emptyList() else (0 until array.length()).map { index ->
        val item = array.getJSONObject(index)
        val models = item.getJSONArray("models")
        ModelCatalog(item.getString("connectionKey"), (0 until models.length()).map { position ->
            val model = models.getJSONObject(position)
            RemoteModel(model.getString("id"), ReasoningSupport.valueOf(model.getString("reasoning")),
                CapabilitySource.valueOf(model.getString("source")), model.optJSONArray("levels")?.let { levels ->
                    (0 until levels.length()).mapNotNull { runCatching { ThinkingEffort.valueOf(levels.getString(it)) }.getOrNull() }
                }, model.optBoolean("explicitOff"), model.optLong("checkedAt"))
        }, item.getLong("updatedAt"))
    }
    private fun writeCatalogs(catalogs: List<ModelCatalog>): JSONArray = JSONArray().apply {
        catalogs.forEach { catalog ->
            val models = JSONArray()
            catalog.models.forEach { model ->
                models.put(JSONObject().put("id", model.id).put("reasoning", model.reasoning.name).put("source", model.source.name)
                    .put("explicitOff", model.explicitOff).put("checkedAt", model.checkedAt).apply {
                        model.thinkingEfforts?.let { put("levels", JSONArray(it.map { level -> level.name })) }
                    })
            }
            put(JSONObject().put("connectionKey", catalog.connectionKey).put("models", models).put("updatedAt", catalog.updatedAt))
        }
    }

}
