package com.ayer.starradio.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * 对应线上 data/tracks.json 的真实结构（2026-12 抓取核对）：
 *
 * {
 *   "schema_version": 1,
 *   "generated_at": "2026-12-10T04:22:48.794Z",
 *   "tracks": [
 *     {
 *       "track_id": "<uuid>",
 *       "title": "...", "artist": "...", "album": "...",
 *       "lyrics": "" 或内联 LRC 字符串（含 [mm:ss.xx][tr]中文翻译 行）,
 *       "published": true,
 *       "published_at": "...", "updated_at": "...",
 *       "audio": { "path": "music/<uuid>.mp3", "bytes": .., "sha256": "..", "mime": "audio/mpeg" },
 *       "cover": { "path": "covers/<uuid>.png", "bytes": .., "sha256": "..", "mime": "image/png" }
 *     }
 *   ],
 *   "studio_release_ledger": { ... }
 * }
 *
 * audio.path / cover.path 是相对于站点根目录的相对路径。
 */
@Serializable
data class CatalogDto(
    @SerialName("schema_version") val schemaVersion: Int? = null,
    @SerialName("generated_at") val generatedAt: String? = null,
    val tracks: List<TrackDto> = emptyList(),
)

@Serializable
data class TrackDto(
    @SerialName("track_id") val trackId: String? = null,
    val id: String? = null,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    /** 真实数据中为字符串（空串或内联 LRC）；用 JsonElement 兼容未来可能出现的对象/数组/URL 形式。 */
    val lyrics: JsonElement? = null,
    @SerialName("lyrics_url") val lyricsUrl: String? = null,
    @SerialName("lrc_url") val lrcUrl: String? = null,
    val published: Boolean? = null,
    @SerialName("published_at") val publishedAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    val audio: JsonElement? = null,
    @SerialName("audio_url") val audioUrl: String? = null,
    val cover: JsonElement? = null,
    @SerialName("cover_url") val coverUrl: String? = null,
)

/** 从 JsonElement 中取出资源路径：既支持 {"path": "..."} 对象，也支持直接字符串。 */
internal fun JsonElement?.assetPath(): String? = when (this) {
    null -> null
    is JsonPrimitive -> contentOrNull?.takeIf { it.isNotBlank() }
    is JsonObject -> listOf("path", "url", "src").firstNotNullOfOrNull { key ->
        (this[key] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
    }
    else -> null
}

internal fun JsonElement?.assetLong(key: String): Long? =
    ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull?.toLongOrNull()

internal fun JsonElement?.assetString(key: String): String? =
    ((this as? JsonObject)?.get(key) as? JsonPrimitive)?.contentOrNull

/** 歌词来源 */
sealed interface LyricsSource {
    data object None : LyricsSource
    data class Inline(val lrc: String) : LyricsSource
    data class Remote(val url: String) : LyricsSource
}

/** 供 UI 与播放器使用的曲目模型（所有 URL 均已解析为绝对地址）。 */
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val audioUrl: String,
    val coverUrl: String?,
    val lyrics: LyricsSource,
    val publishedAt: String?,
    val updatedAt: String?,
    val audioBytes: Long?,
    val audioMime: String?,
    /** 已知时长（毫秒）；本机音乐来自 MediaStore，线上曲目为播放/探测后记录 */
    val durationMs: Long? = null,
) {
    val hasLyrics: Boolean get() = lyrics !is LyricsSource.None
}

data class Catalog(
    val schemaVersion: Int?,
    val generatedAt: String?,
    val tracks: List<Track>,
)

/** 一行同步歌词（原文 + 可选翻译）。 */
data class LyricLine(
    val timeMs: Long,
    val text: String,
    val translation: String? = null,
)
