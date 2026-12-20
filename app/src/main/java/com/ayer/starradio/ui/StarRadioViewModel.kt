package com.ayer.starradio.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ayer.starradio.StarRadioApplication
import com.ayer.starradio.data.CatalogState
import com.ayer.starradio.data.LyricLine
import com.ayer.starradio.data.ThemeSkin
import com.ayer.starradio.data.Track
import com.ayer.starradio.data.UserPreferences
import com.ayer.starradio.icon.AppIconManager
import com.ayer.starradio.playback.PlaybackUiState
import com.ayer.starradio.playback.PlayerController
import com.ayer.starradio.playback.RepeatMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class StarRadioViewModel(app: Application) : AndroidViewModel(app) {

    private val appCtx = app as StarRadioApplication
    private val catalogRepo = appCtx.catalogRepository
    private val prefsRepo = appCtx.preferencesRepository

    val player = PlayerController(appCtx)

    val catalogState: StateFlow<CatalogState> = catalogRepo.state
    val playback: StateFlow<PlaybackUiState> = player.state

    val prefs: StateFlow<UserPreferences> = prefsRepo.preferences
        .stateIn(viewModelScope, SharingStarted.Eagerly, UserPreferences())

    private val _lyrics = MutableStateFlow<LyricsUiState>(LyricsUiState())
    val lyrics: StateFlow<LyricsUiState> = _lyrics.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /** 冷启动品牌页状态：保存在 ViewModel 中，旋转屏幕/配置变更不会重复播放启动页。 */
    private val _showSplash = MutableStateFlow(true)
    val showSplash: StateFlow<Boolean> = _showSplash.asStateFlow()

    private val _prefsLoaded = MutableStateFlow(false)
    val prefsLoaded: StateFlow<Boolean> = _prefsLoaded.asStateFlow()

    private var modesRestored = false

    init {
        player.connect()
        viewModelScope.launch {
            prefsRepo.preferences.first()
            _prefsLoaded.value = true
        }
        viewModelScope.launch { catalogRepo.loadCachedThenRefresh() }
        viewModelScope.launch {
            catalogRepo.state.collect { st ->
                player.updateLibrary(st.tracks)
            }
        }
        viewModelScope.launch {
            player.state.collect { pb ->
                if (!modesRestored && pb.connected) {
                    modesRestored = true
                    val p = prefsRepo.preferences.first()
                    player.restoreModes(p.shuffleEnabled, RepeatMode.fromPref(p.repeatMode))
                }
            }
        }
        viewModelScope.launch {
            player.playEvents.collect { id -> prefsRepo.addHistory(id) }
        }
        viewModelScope.launch {
            player.state.collect { pb ->
                val t = pb.currentTrack
                if (t != null && (_lyrics.value.trackId != t.id || (t.hasLyrics && _lyrics.value.lines.isEmpty() && !_lyrics.value.loading))) {
                    loadLyrics(t)
                }
                if (t == null && _lyrics.value.trackId != null) _lyrics.value = LyricsUiState()
            }
        }
    }

    private fun loadLyrics(track: Track) {
        _lyrics.value = LyricsUiState(trackId = track.id, loading = track.hasLyrics, lines = emptyList())
        if (!track.hasLyrics) return
        viewModelScope.launch {
            val lines = runCatching { catalogRepo.loadLyrics(track) }.getOrDefault(emptyList())
            if (_lyrics.value.trackId == track.id) {
                _lyrics.value = LyricsUiState(trackId = track.id, loading = false, lines = lines)
            }
        }
    }

    fun refresh() {
        viewModelScope.launch {
            val ok = catalogRepo.refresh()
            _message.value = if (ok) "曲库已同步（${catalogRepo.state.value.tracks.size} 首）" else "同步失败，已继续使用本地缓存"
        }
    }

    fun consumeMessage() { _message.value = null }

    fun markSplashFinished() { _showSplash.value = false }

    fun play(track: Track, queue: List<Track>) = player.playTrack(track, queue)

    fun toggleFavorite(trackId: String) {
        viewModelScope.launch { prefsRepo.toggleFavorite(trackId) }
    }

    /**
     * 纯应用内响应式主题切换：仅更新 DataStore 状态，绝不调用 PackageManager 或 recreate()。
     * 若开启了「同步更换桌面图标」，仅记录期望图标并在返回桌面（onStop）时延迟更新。
     */
    fun setThemeSkin(skin: ThemeSkin) {
        viewModelScope.launch {
            prefsRepo.setThemeSkin(skin)
            val p = prefsRepo.preferences.first()
            if (p.syncLauncherIcon) {
                appCtx.desiredLauncherIcon = skin
                prefsRepo.setLauncherIconSkin(skin)
                if (AppIconManager.hasPendingChange(appCtx, skin)) {
                    _message.value = "已选择，返回桌面后图标将自动更新"
                }
            }
        }
    }

    fun setSyncLauncherIcon(enabled: Boolean) {
        viewModelScope.launch {
            prefsRepo.setSyncLauncherIcon(enabled)
            if (enabled) {
                val skin = prefsRepo.preferences.first().themeSkin
                appCtx.desiredLauncherIcon = skin
                prefsRepo.setLauncherIconSkin(skin)
                if (AppIconManager.hasPendingChange(appCtx, skin)) {
                    _message.value = "已选择，返回桌面后图标将自动更新"
                }
            }
        }
    }

    /** 单独设置桌面图标（仅在关闭“同步桌面图标”时使用），同样延迟到退到后台时生效。 */
    fun setLauncherIcon(skin: ThemeSkin) {
        viewModelScope.launch {
            appCtx.desiredLauncherIcon = skin
            prefsRepo.setLauncherIconSkin(skin)
            if (AppIconManager.hasPendingChange(appCtx, skin)) {
                _message.value = "已选择，返回桌面后图标将自动更新"
            }
        }
    }

    fun clearHistory() {
        viewModelScope.launch { prefsRepo.clearHistory() }
    }

    fun toggleShuffle() {
        player.toggleShuffle()
        viewModelScope.launch { prefsRepo.setShuffle(player.state.value.shuffleEnabled) }
    }

    fun cycleRepeat() {
        player.cycleRepeatMode()
        viewModelScope.launch { prefsRepo.setRepeatMode(player.state.value.repeatMode.toPref()) }
    }

    fun adjustLyricOffset(trackId: String, deltaMs: Long) {
        viewModelScope.launch { prefsRepo.adjustLyricOffset(trackId, deltaMs) }
    }

    fun resetLyricOffset(trackId: String) {
        viewModelScope.launch { prefsRepo.resetLyricOffset(trackId) }
    }

    fun cacheSizeBytes(): Long = catalogRepo.cacheSizeBytes()

    override fun onCleared() {
        player.release()
        super.onCleared()
    }
}

data class LyricsUiState(
    val trackId: String? = null,
    val loading: Boolean = false,
    val lines: List<LyricLine> = emptyList(),
)
