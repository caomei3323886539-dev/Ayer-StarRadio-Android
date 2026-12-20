package com.ayer.starradio.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.time.Instant
import java.util.UUID

@Serializable
data class UserPlaylist(
    val id: String,
    val name: String,
    val trackIds: List<String> = emptyList(),
    val createdAtMs: Long = 0L,
    val updatedAtMs: Long = 0L,
)

@Serializable
data class BackupPlaylistDto(
    val id: String,
    val name: String,
    val trackIds: List<String>,
    val createdAt: Long,
    val updatedAt: Long,
)

@Serializable
data class StarRadioBackupDto(
    val schema_version: Int = 1,
    val exported_at: String,
    val favorites: List<String>,
    val recent_plays: List<String>,
    val playlists: List<BackupPlaylistDto>,
)

data class BackupImportResult(
    val favorites: List<String>,
    val recentPlays: List<String>,
    val playlists: List<UserPlaylist>,
) {
    val isEmpty: Boolean get() = favorites.isEmpty() && recentPlays.isEmpty() && playlists.isEmpty()
}

/**
 * 标准 UTF-8 JSON 存档编解码器：
 * - 导出格式包含 schema_version / exported_at / favorites / recent_plays / playlists；
 * - 导入容错支持本机导出结构及网页版常见收藏、最近播放、歌单字段变体。
 */
object BackupCodec {
    private val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val lenientJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun encode(
        prefs: UserPreferences,
        exportedAtIso: String = Instant.now().toString(),
    ): String {
        val dto = StarRadioBackupDto(
            schema_version = 1,
            exported_at = exportedAtIso,
            favorites = prefs.favoriteIds.toList(),
            recent_plays = prefs.history.map { it.trackId }.distinct(),
            playlists = prefs.playlists.map { pl ->
                BackupPlaylistDto(
                    id = pl.id,
                    name = pl.name,
                    trackIds = pl.trackIds.distinct(),
                    createdAt = pl.createdAtMs,
                    updatedAt = pl.updatedAtMs,
                )
            },
        )
        return prettyJson.encodeToString(dto)
    }

    fun decode(rawJson: String, nowMs: Long = System.currentTimeMillis()): BackupImportResult {
        val root = lenientJson.parseToJsonElement(rawJson.trim().removePrefix("\uFEFF")).jsonObject

        // 兼容嵌套在 data / backup / state 下的网页版存档
        val container = listOfNotNull(
            root["data"] as? JsonObject,
            root["backup"] as? JsonObject,
            root["state"] as? JsonObject,
        ).firstOrNull() ?: root

        val favorites = extractIdList(
            container["favorites"]
                ?: container["favoriteIds"]
                ?: container["favorite_ids"]
                ?: container["likes"]
                ?: root["favorites"]
                ?: root["favoriteIds"],
        )

        val recentPlays = extractIdList(
            container["recent_plays"]
                ?: container["recentPlays"]
                ?: container["history"]
                ?: container["recent"]
                ?: root["recent_plays"]
                ?: root["recentPlays"]
                ?: root["history"],
        )

        val playlists = extractPlaylists(
            container["playlists"]
                ?: container["customPlaylists"]
                ?: container["custom_playlists"]
                ?: root["playlists"],
            nowMs = nowMs,
        )

        return BackupImportResult(
            favorites = favorites.distinct(),
            recentPlays = recentPlays.distinct(),
            playlists = playlists,
        )
    }

    private fun extractIdList(element: JsonElement?): List<String> {
        val arr = element as? JsonArray ?: return emptyList()
        return arr.mapNotNull { item ->
            when (item) {
                is JsonPrimitive -> item.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                is JsonObject -> (
                    item["trackId"]
                        ?: item["track_id"]
                        ?: item["id"]
                    )?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                else -> null
            }
        }
    }

    private fun extractPlaylists(element: JsonElement?, nowMs: Long): List<UserPlaylist> {
        val arr = element as? JsonArray ?: return emptyList()
        val seenIds = HashSet<String>()
        return arr.mapNotNull { item ->
            val obj = item as? JsonObject ?: return@mapNotNull null
            val name = (obj["name"] ?: obj["title"])?.jsonPrimitive?.contentOrNull?.trim()
                ?.takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val rawId = (obj["id"] ?: obj["playlistId"] ?: obj["playlist_id"])
                ?.jsonPrimitive?.contentOrNull?.trim()?.takeIf { it.isNotEmpty() }
                ?: "pl-" + UUID.randomUUID().toString().take(8)
            val id = if (seenIds.add(rawId)) rawId else rawId + "-" + UUID.randomUUID().toString().take(4)
            val trackIds = extractIdList(
                obj["trackIds"] ?: obj["track_ids"] ?: obj["tracks"] ?: obj["items"],
            ).distinct()
            val createdAt = parseTimestamp(obj["createdAt"] ?: obj["created_at"] ?: obj["createdAtMs"]) ?: nowMs
            val updatedAt = parseTimestamp(obj["updatedAt"] ?: obj["updated_at"] ?: obj["updatedAtMs"]) ?: createdAt
            UserPlaylist(
                id = id,
                name = name,
                trackIds = trackIds,
                createdAtMs = createdAt,
                updatedAtMs = updatedAt,
            )
        }
    }

    private fun parseTimestamp(el: JsonElement?): Long? {
        val prim = el as? JsonPrimitive ?: return null
        prim.longOrNull?.let { return it }
        val text = prim.contentOrNull?.trim() ?: return null
        return runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()
    }
}
