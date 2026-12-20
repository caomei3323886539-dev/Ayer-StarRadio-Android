package com.ayer.starradio.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.util.UUID

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "star_radio_prefs")

enum class ThemeSkin { DEFAULT, SLETIA }

enum class RepeatModePref { OFF, ALL, ONE }

enum class PlayerVisualMode { COVER, VINYL }

@Serializable
data class HistoryEntry(val trackId: String, val playedAtMs: Long)

data class UserPreferences(
    val themeSkin: ThemeSkin = ThemeSkin.DEFAULT,
    /** 切换主题时是否同步更换桌面图标 */
    val syncLauncherIcon: Boolean = true,
    /** 桌面图标当前应呈现的皮肤（与 syncLauncherIcon 配合） */
    val launcherIconSkin: ThemeSkin = ThemeSkin.DEFAULT,
    val favoriteIds: Set<String> = emptySet(),
    /** 最近播放，按时间倒序，最多 50 条 */
    val history: List<HistoryEntry> = emptyList(),
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatModePref = RepeatModePref.OFF,
    /** 正在播放页视觉模式：方形封面 / 黑胶唱片 */
    val playerVisualMode: PlayerVisualMode = PlayerVisualMode.COVER,
    /** 用户自定义歌单 */
    val playlists: List<UserPlaylist> = emptyList(),
)

class UserPreferencesRepository(private val context: Context) {

    companion object {
        const val MAX_HISTORY = 50
        private val KEY_THEME = stringPreferencesKey("theme_skin")
        private val KEY_SYNC_ICON = booleanPreferencesKey("sync_launcher_icon")
        private val KEY_ICON_SKIN = stringPreferencesKey("launcher_icon_skin")
        private val KEY_FAVORITES = stringPreferencesKey("favorite_ids_json")
        private val KEY_HISTORY = stringPreferencesKey("history_json")
        private val KEY_SHUFFLE = booleanPreferencesKey("shuffle_enabled")
        private val KEY_REPEAT = stringPreferencesKey("repeat_mode")
        private val KEY_VISUAL_MODE = stringPreferencesKey("player_visual_mode")
        private val KEY_PLAYLISTS = stringPreferencesKey("playlists_json")
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val stringList = ListSerializer(String.serializer())
    private val historyList = ListSerializer(HistoryEntry.serializer())
    private val playlistList = ListSerializer(UserPlaylist.serializer())

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { p ->
        UserPreferences(
            themeSkin = p[KEY_THEME].toSkin(),
            syncLauncherIcon = p[KEY_SYNC_ICON] ?: true,
            launcherIconSkin = p[KEY_ICON_SKIN].toSkin(),
            favoriteIds = p[KEY_FAVORITES]?.let { runCatching { json.decodeFromString(stringList, it).toSet() }.getOrNull() } ?: emptySet(),
            history = p[KEY_HISTORY]?.let { runCatching { json.decodeFromString(historyList, it) }.getOrNull() } ?: emptyList(),
            shuffleEnabled = p[KEY_SHUFFLE] ?: false,
            repeatMode = runCatching { RepeatModePref.valueOf(p[KEY_REPEAT] ?: "OFF") }.getOrDefault(RepeatModePref.OFF),
            playerVisualMode = runCatching { PlayerVisualMode.valueOf(p[KEY_VISUAL_MODE] ?: "COVER") }.getOrDefault(PlayerVisualMode.COVER),
            playlists = p[KEY_PLAYLISTS]?.let { runCatching { json.decodeFromString(playlistList, it) }.getOrNull() } ?: emptyList(),
        )
    }

    private fun String?.toSkin(): ThemeSkin = if (this == ThemeSkin.SLETIA.name) ThemeSkin.SLETIA else ThemeSkin.DEFAULT

    suspend fun setThemeSkin(skin: ThemeSkin) {
        context.dataStore.edit { it[KEY_THEME] = skin.name }
    }

    suspend fun setSyncLauncherIcon(enabled: Boolean) {
        context.dataStore.edit { it[KEY_SYNC_ICON] = enabled }
    }

    suspend fun setLauncherIconSkin(skin: ThemeSkin) {
        context.dataStore.edit { it[KEY_ICON_SKIN] = skin.name }
    }

    suspend fun setPlayerVisualMode(mode: PlayerVisualMode) {
        context.dataStore.edit { it[KEY_VISUAL_MODE] = mode.name }
    }

    /** 切换收藏状态，返回切换后是否已收藏。 */
    suspend fun toggleFavorite(trackId: String): Boolean {
        var nowFav = false
        context.dataStore.edit { p ->
            val cur = p[KEY_FAVORITES]?.let { runCatching { json.decodeFromString(stringList, it) }.getOrNull() } ?: emptyList()
            val set = cur.toMutableSet()
            nowFav = if (trackId in set) { set.remove(trackId); false } else { set.add(trackId); true }
            p[KEY_FAVORITES] = json.encodeToString(stringList, set.toList())
        }
        return nowFav
    }

    suspend fun addHistory(trackId: String) {
        val now = System.currentTimeMillis()
        context.dataStore.edit { p ->
            val cur = p[KEY_HISTORY]?.let { runCatching { json.decodeFromString(historyList, it) }.getOrNull() } ?: emptyList()
            val updated = (listOf(HistoryEntry(trackId, now)) + cur.filterNot { it.trackId == trackId }).take(MAX_HISTORY)
            p[KEY_HISTORY] = json.encodeToString(historyList, updated)
        }
    }

    suspend fun clearHistory() {
        context.dataStore.edit { it.remove(KEY_HISTORY) }
    }

    suspend fun setShuffle(enabled: Boolean) {
        context.dataStore.edit { it[KEY_SHUFFLE] = enabled }
    }

    suspend fun setRepeatMode(mode: RepeatModePref) {
        context.dataStore.edit { it[KEY_REPEAT] = mode.name }
    }

    suspend fun createPlaylist(name: String, initialTrackId: String? = null): UserPlaylist {
        val trimmed = name.trim().ifBlank { "未命名歌单" }
        val now = System.currentTimeMillis()
        val created = UserPlaylist(
            id = "pl-" + UUID.randomUUID().toString().take(8),
            name = trimmed,
            trackIds = listOfNotNull(initialTrackId),
            createdAtMs = now,
            updatedAtMs = now,
        )
        context.dataStore.edit { p ->
            val cur = decodePlaylists(p)
            p[KEY_PLAYLISTS] = json.encodeToString(playlistList, listOf(created) + cur)
        }
        return created
    }

    suspend fun renamePlaylist(playlistId: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        val now = System.currentTimeMillis()
        context.dataStore.edit { p ->
            val cur = decodePlaylists(p)
            val updated = cur.map { pl ->
                if (pl.id == playlistId) pl.copy(name = trimmed, updatedAtMs = now) else pl
            }
            p[KEY_PLAYLISTS] = json.encodeToString(playlistList, updated)
        }
    }

    suspend fun deletePlaylist(playlistId: String) {
        context.dataStore.edit { p ->
            val cur = decodePlaylists(p)
            p[KEY_PLAYLISTS] = json.encodeToString(playlistList, cur.filterNot { it.id == playlistId })
        }
    }

    /** 将歌曲加入歌单；已存在则返回 false。 */
    suspend fun addTrackToPlaylist(playlistId: String, trackId: String): Boolean {
        var added = false
        val now = System.currentTimeMillis()
        context.dataStore.edit { p ->
            val cur = decodePlaylists(p)
            val updated = cur.map { pl ->
                if (pl.id == playlistId) {
                    if (trackId in pl.trackIds) pl
                    else {
                        added = true
                        pl.copy(trackIds = pl.trackIds + trackId, updatedAtMs = now)
                    }
                } else pl
            }
            p[KEY_PLAYLISTS] = json.encodeToString(playlistList, updated)
        }
        return added
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        val now = System.currentTimeMillis()
        context.dataStore.edit { p ->
            val cur = decodePlaylists(p)
            val updated = cur.map { pl ->
                if (pl.id == playlistId) pl.copy(trackIds = pl.trackIds.filterNot { it == trackId }, updatedAtMs = now)
                else pl
            }
            p[KEY_PLAYLISTS] = json.encodeToString(playlistList, updated)
        }
    }

    /** 合并导入的 JSON 存档（不清空本地既有收藏与歌单，同名/同 ID 歌单自动去重合并）。 */
    suspend fun mergeBackup(imported: BackupImportResult): Triple<Int, Int, Int> {
        var favAdded = 0
        var plMerged = 0
        var recentAdded = 0
        val now = System.currentTimeMillis()
        context.dataStore.edit { p ->
            if (imported.favorites.isNotEmpty()) {
                val cur = p[KEY_FAVORITES]?.let { runCatching { json.decodeFromString(stringList, it) }.getOrNull() } ?: emptyList()
                val set = LinkedHashSet(cur)
                val before = set.size
                set.addAll(imported.favorites)
                favAdded = set.size - before
                p[KEY_FAVORITES] = json.encodeToString(stringList, set.toList())
            }
            if (imported.recentPlays.isNotEmpty()) {
                val cur = p[KEY_HISTORY]?.let { runCatching { json.decodeFromString(historyList, it) }.getOrNull() } ?: emptyList()
                val existingIds = cur.map { it.trackId }.toSet()
                val newEntries = imported.recentPlays.filterNot { it in existingIds }.mapIndexed { idx, id ->
                    HistoryEntry(id, now - (idx + 1) * 1000L)
                }
                recentAdded = newEntries.size
                if (newEntries.isNotEmpty()) {
                    val merged = (cur + newEntries).take(MAX_HISTORY)
                    p[KEY_HISTORY] = json.encodeToString(historyList, merged)
                }
            }
            if (imported.playlists.isNotEmpty()) {
                val cur = decodePlaylists(p).toMutableList()
                for (incoming in imported.playlists) {
                    val existingIdx = cur.indexOfFirst { it.id == incoming.id || it.name.equals(incoming.name, ignoreCase = true) }
                    if (existingIdx >= 0) {
                        val old = cur[existingIdx]
                        val mergedTracks = (old.trackIds + incoming.trackIds).distinct()
                        cur[existingIdx] = old.copy(trackIds = mergedTracks, updatedAtMs = maxOf(old.updatedAtMs, incoming.updatedAtMs))
                    } else {
                        cur.add(0, incoming)
                    }
                    plMerged++
                }
                p[KEY_PLAYLISTS] = json.encodeToString(playlistList, cur)
            }
        }
        return Triple(favAdded, plMerged, recentAdded)
    }

    private fun decodePlaylists(p: Preferences): List<UserPlaylist> =
        p[KEY_PLAYLISTS]?.let { runCatching { json.decodeFromString(playlistList, it) }.getOrNull() } ?: emptyList()
}
