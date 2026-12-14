package com.eliyasqashqaei.persianmusicplayer.sync

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Local registry only: adding/removing a server never changes another server.
 * Credentials are intentionally not stored in this registry. A future
 * credential vault must use Android Keystore-backed encryption.
 */
class ServerRegistry(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("server_registry_v1", Context.MODE_PRIVATE)

    @Synchronized
    fun all(): List<ServerConfig> {
        val raw = prefs.getString(KEY_SERVERS, "[]") ?: "[]"
        val array = JSONArray(raw)
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                runCatching { item.toConfig() }.getOrNull()?.let(::add)
            }
        }
    }

    @Synchronized
    fun add(
        name: String,
        baseUrl: String,
        role: ServerRole = ServerRole.CUSTOM,
        canRead: Boolean = true,
        canWrite: Boolean = false,
        priority: Int = 100
    ): ServerConfig {
        val normalized = normalizeBaseUrl(baseUrl)
        require(name.isNotBlank()) { "نام سرور خالی است." }
        require(normalized.startsWith("https://") || isLocalDevelopmentUrl(normalized)) {
            "برای سرورهای اینترنتی فقط HTTPS مجاز است."
        }
        require(all().none { it.baseUrl.equals(normalized, ignoreCase = true) }) {
            "این نشانی قبلاً ثبت شده است."
        }
        val config = ServerConfig(
            id = UUID.randomUUID().toString(),
            name = name.trim(),
            baseUrl = normalized,
            role = role,
            canRead = canRead,
            canWrite = canWrite,
            priority = priority
        )
        save(all() + config)
        return config
    }

    @Synchronized
    fun update(config: ServerConfig) {
        require(all().any { it.id == config.id }) { "سرور پیدا نشد." }
        require(config.baseUrl.startsWith("https://") || isLocalDevelopmentUrl(config.baseUrl))
        save(all().map { if (it.id == config.id) config.copy(baseUrl = normalizeBaseUrl(config.baseUrl)) else it })
    }

    @Synchronized
    fun remove(serverId: String) {
        save(all().filterNot { it.id == serverId })
    }

    fun enabledReadable(): List<ServerConfig> =
        all().filter { it.enabled && it.canRead }.sortedBy { it.priority }

    fun enabledWritable(): List<ServerConfig> =
        all().filter { it.enabled && it.canWrite }.sortedBy { it.priority }

    private fun save(servers: List<ServerConfig>) {
        val array = JSONArray()
        servers.forEach { array.put(it.toJson()) }
        check(prefs.edit().putString(KEY_SERVERS, array.toString()).commit()) {
            "ذخیره تنظیمات سرورها انجام نشد."
        }
    }

    private fun ServerConfig.toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("baseUrl", baseUrl)
        put("role", role.name); put("enabled", enabled); put("priority", priority)
        put("canRead", canRead); put("canWrite", canWrite); put("apiVersion", apiVersion)
    }

    private fun JSONObject.toConfig() = ServerConfig(
        id = getString("id"),
        name = getString("name"),
        baseUrl = getString("baseUrl"),
        role = runCatching { ServerRole.valueOf(optString("role", "CUSTOM")) }.getOrDefault(ServerRole.CUSTOM),
        enabled = optBoolean("enabled", true),
        priority = optInt("priority", 100),
        canRead = optBoolean("canRead", true),
        canWrite = optBoolean("canWrite", false),
        apiVersion = optInt("apiVersion", 1)
    )

    private fun normalizeBaseUrl(value: String): String = value.trim().trimEnd('/')

    private fun isLocalDevelopmentUrl(url: String): Boolean =
        url.startsWith("http://localhost") || url.startsWith("http://10.0.2.2") ||
            url.startsWith("http://127.0.0.1")

    private companion object { const val KEY_SERVERS = "servers" }
}
