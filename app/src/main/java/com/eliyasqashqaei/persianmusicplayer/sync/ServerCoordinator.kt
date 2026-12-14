package com.eliyasqashqaei.persianmusicplayer.sync

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URLEncoder
import java.net.URL
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors

/**
 * Provider contract (v1):
 * GET  {baseUrl}/api/v1/health
 * GET  {baseUrl}/api/v1/lyrics/{trackKey}?language=fa
 * POST {baseUrl}/api/v1/lyrics
 *
 * GET lyric response: {"records":[{"trackKey":"...","language":"fa",
 * "lines":[...],"updatedAt":123,"revision":"..."}]}
 *
 * POST body: {"trackKey":"...","language":"fa","lines":[...],
 * "clientRecordId":"..."}
 *
 * Servers are queried independently. Writes are sent only to explicitly
 * selected writable server IDs; there is no implicit cross-server overwrite.
 */
class ServerCoordinator(private val registry: ServerRegistry) {
    private val executor = Executors.newFixedThreadPool(3)

    fun checkHealth(server: ServerConfig): ServerHealth {
        val now = System.currentTimeMillis()
        return try {
            val connection = open(server, "/api/v1/health", "GET")
            val code = connection.responseCode
            connection.disconnect()
            ServerHealth(server.id, code in 200..299, now, "HTTP $code")
        } catch (error: Exception) {
            ServerHealth(server.id, false, now, error.message ?: "Connection failed")
        }
    }

    fun fetchLyrics(trackKey: String, language: String = "fa"): List<LyricRecord> {
        require(trackKey.isNotBlank())
        val key = URLEncoder.encode(trackKey, StandardCharsets.UTF_8.name())
        val lang = URLEncoder.encode(language, StandardCharsets.UTF_8.name())
        return registry.enabledReadable().mapNotNull { server ->
            runCatching { fetchFrom(server, key, lang) }.getOrNull()
        }.flatten()
    }

    /** Explicit destination prevents accidental fan-out and server collisions. */
    fun saveLyrics(
        targetServerId: String,
        trackKey: String,
        language: String,
        lines: List<String>,
        clientRecordId: String
    ): Boolean {
        val server = registry.enabledWritable().firstOrNull { it.id == targetServerId }
            ?: throw IllegalArgumentException("سرور مقصد فعال یا مجاز به نوشتن نیست.")
        require(trackKey.isNotBlank() && lines.isNotEmpty())
        val body = JSONObject().apply {
            put("trackKey", trackKey)
            put("language", language)
            put("lines", JSONArray(lines))
            put("clientRecordId", clientRecordId)
        }
        val connection = open(server, "/api/v1/lyrics", "POST")
        return try {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body.toString().toByteArray(StandardCharsets.UTF_8)) }
            connection.responseCode in 200..299
        } finally {
            connection.disconnect()
        }
    }

    fun merge(records: List<LyricRecord>): LyricMergeResult {
        if (records.isEmpty()) return LyricMergeResult(null, emptyList(), emptyList())
        val unique = records.distinctBy {
            listOf(it.serverId, it.trackKey, it.language, it.revision ?: it.updatedAtEpochMs.toString()).joinToString("|")
        }
        val newestTime = unique.maxOf { it.updatedAtEpochMs }
        val newest = unique.filter { it.updatedAtEpochMs == newestTime }
        val conflicts = newest.groupBy { it.trackKey to it.language }
            .values.filter { group -> group.map { it.linesJson }.distinct().size > 1 }
            .map { group -> LyricConflict(group.first().trackKey, group.first().language, group) }
        // On a timestamp tie with different content, do not silently pick a winner.
        val selected = if (conflicts.isEmpty()) newest.sortedBy { record ->
            registry.all().firstOrNull { it.id == record.serverId }?.priority ?: Int.MAX_VALUE
        }.firstOrNull() else null
        return LyricMergeResult(selected, conflicts, unique)
    }

    private fun fetchFrom(server: ServerConfig, encodedKey: String, encodedLanguage: String): List<LyricRecord> {
        val connection = open(server, "/api/v1/lyrics/$encodedKey?language=$encodedLanguage", "GET")
        return try {
            if (connection.responseCode !in 200..299) return emptyList()
            val json = connection.inputStream.bufferedReader().use { it.readText() }
            val array = JSONObject(json).optJSONArray("records") ?: JSONArray()
            buildList {
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    val lines = item.optJSONArray("lines") ?: JSONArray()
                    add(LyricRecord(
                        trackKey = item.optString("trackKey", ""),
                        serverId = server.id,
                        language = item.optString("language", encodedLanguage),
                        linesJson = lines.toString(),
                        updatedAtEpochMs = item.optLong("updatedAt", 0L),
                        revision = item.optString("revision").takeIf { it.isNotBlank() }
                    ))
                }
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun open(server: ServerConfig, path: String, method: String): HttpURLConnection {
        val connection = (URL(server.baseUrl + path).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = 7000
            readTimeout = 9000
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("X-Client-Api-Version", server.apiVersion.toString())
        }
        return connection
    }

    fun close() { executor.shutdown() }
}
