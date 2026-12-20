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
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "star_radio_prefs")

enum class ThemeSkin { DEFAULT, SLETIA }

enum class RepeatModePref { OFF, ALL, ONE }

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
    /** 按曲目保存的歌词时间偏移（毫秒）：正值=歌词提前，负值=歌词延后。 */
    val lyricOffsetsMs: Map<String, Long> = emptyMap(),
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
        private val KEY_LYRIC_OFFSETS = stringPreferencesKey("lyric_offsets_json")
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val stringList = ListSerializer(String.serializer())
    private val historyList = ListSerializer(HistoryEntry.serializer())
    private val offsetMap = MapSerializer(String.serializer(), Long.serializer())

    val preferences: Flow<UserPreferences> = context.dataStore.data.map { p ->
        UserPreferences(
            themeSkin = p[KEY_THEME].toSkin(),
            syncLauncherIcon = p[KEY_SYNC_ICON] ?: true,
            launcherIconSkin = p[KEY_ICON_SKIN].toSkin(),
            favoriteIds = p[KEY_FAVORITES]?.let { runCatching { json.decodeFromString(stringList, it).toSet() }.getOrNull() } ?: emptySet(),
            history = p[KEY_HISTORY]?.let { runCatching { json.decodeFromString(historyList, it) }.getOrNull() } ?: emptyList(),
            shuffleEnabled = p[KEY_SHUFFLE] ?: false,
            repeatMode = runCatching { RepeatModePref.valueOf(p[KEY_REPEAT] ?: "OFF") }.getOrDefault(RepeatModePref.OFF),
            lyricOffsetsMs = p[KEY_LYRIC_OFFSETS]?.let { runCatching { json.decodeFromString(offsetMap, it) }.getOrNull() } ?: emptyMap(),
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

    /** 切换收藏状态，返回切换后是否已收藏。 */
    suspend fun toggleFavorite(trackId: String): Boolean {
        var nowFav = false
        context.dataStore.edit { p ->
            val cur = p[KEY_FAVORITES]?.let { runCatching { json.decodeFromString(stringList, it) }.getOrNull() } ?: emptyList()
            val next = if (trackId in cur) cur - trackId else cur + trackId
            nowFav = trackId in next
            p[KEY_FAVORITES] = json.encodeToString(stringList, next)
        }
        return nowFav
    }

    suspend fun addHistory(trackId: String) {
        context.dataStore.edit { p ->
            val cur = p[KEY_HISTORY]?.let { runCatching { json.decodeFromString(historyList, it) }.getOrNull() } ?: emptyList()
            val next = (listOf(HistoryEntry(trackId, System.currentTimeMillis())) + cur.filter { it.trackId != trackId })
                .take(MAX_HISTORY)
            p[KEY_HISTORY] = json.encodeToString(historyList, next)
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

    suspend fun adjustLyricOffset(trackId: String, deltaMs: Long) {
        context.dataStore.edit { p ->
            val cur = p[KEY_LYRIC_OFFSETS]?.let { runCatching { json.decodeFromString(offsetMap, it) }.getOrNull() }?.toMutableMap() ?: mutableMapOf()
            val next = ((cur[trackId] ?: 0L) + deltaMs).coerceIn(-30_000L, 30_000L)
            if (next == 0L) cur.remove(trackId) else cur[trackId] = next
            p[KEY_LYRIC_OFFSETS] = json.encodeToString(offsetMap, cur)
        }
    }

    suspend fun resetLyricOffset(trackId: String) {
        context.dataStore.edit { p ->
            val cur = p[KEY_LYRIC_OFFSETS]?.let { runCatching { json.decodeFromString(offsetMap, it) }.getOrNull() }?.toMutableMap() ?: return@edit
            cur.remove(trackId)
            p[KEY_LYRIC_OFFSETS] = json.encodeToString(offsetMap, cur)
        }
    }
}
