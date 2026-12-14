package com.eliyasqashqaei.persianmusicplayer.sync

/**
 * A server is an independent storage provider. Its ID is generated once and is
 * never derived from its URL, so changing a URL does not merge two providers.
 */
enum class ServerRole { LYRICS, TRANSLATIONS, BACKUP, CATALOG, CUSTOM }

data class ServerConfig(
    val id: String,
    val name: String,
    val baseUrl: String,
    val role: ServerRole = ServerRole.CUSTOM,
    val enabled: Boolean = true,
    val priority: Int = 100,
    val canRead: Boolean = true,
    val canWrite: Boolean = false,
    val apiVersion: Int = 1
)

data class ServerHealth(
    val serverId: String,
    val reachable: Boolean,
    val checkedAtEpochMs: Long,
    val message: String? = null
)

/** Stable identity should be a content fingerprint or canonical catalog ID,
 * never only the visible song title.
 */
data class LyricRecord(
    val trackKey: String,
    val serverId: String,
    val language: String,
    val linesJson: String,
    val updatedAtEpochMs: Long,
    val revision: String? = null
)

data class LyricConflict(
    val trackKey: String,
    val language: String,
    val candidates: List<LyricRecord>
)

data class LyricMergeResult(
    val selected: LyricRecord?,
    val conflicts: List<LyricConflict>,
    val allVersions: List<LyricRecord>
)
