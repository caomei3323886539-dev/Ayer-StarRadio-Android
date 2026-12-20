package com.ayer.starradio.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ayer.starradio.StarRadioApplication
import com.ayer.starradio.data.BackupCodec
import com.ayer.starradio.data.CatalogRepository
import com.ayer.starradio.data.CatalogState
import com.ayer.starradio.data.LocalMusicScanner
import com.ayer.starradio.data.LyricLine
import com.ayer.starradio.data.OfflineAudioCacheManager
import com.ayer.starradio.data.OfflineCacheState
import com.ayer.starradio.data.PlayerVisualMode
import com.ayer.starradio.data.ThemeSkin
import com.ayer.starradio.data.Track
import com.ayer.starradio.data.UserPreferences
import com.ayer.starradio.data.UserPreferencesRepository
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
    private val catalogRepo = CatalogRepository(app)
    private val prefsRepo = UserPreferencesRepository(app)
    val offlineCacheManager = OfflineAudioCacheManager(app)
    val player = PlayerController(app, uriResolver = offlineCacheManager::resolvePlaybackUri)

    val catalog: StateFlow<CatalogState> = catalogRepo.state
    val playback: StateFlow<PlaybackUiState> = player.state
    val offlineCache: StateFlow<OfflineCacheState> = offlineCacheManager.state
    val prefs: StateFlow<UserPreferences> = prefsRepo.preferences.stateIn(
        scope = viewModelScope,
        started = SharingStarted.Eagerly,
        initialValue = UserPreferences(),
    )

    private val _localTracks = MutableStateFlow<List<Track>>(emptyList())
    val localTracks: StateFlow<List<Track>> = _localTracks.asStateFlow()

    private val _localScanning = MutableStateFlow(false)
    val localScanning: StateFlow<Boolean> = _localScanning.asStateFlow()

    private val _lyrics = MutableStateFlow(LyricsUiState())
    val lyrics: StateFlow<LyricsUiState> = _lyrics.asStateFlow()

    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    private val _showSplash = MutableStateFlow(true)
    val showSplash: StateFlow<Boolean> = _showSplash.asStateFlow()

    private val _prefsLoaded = MutableStateFlow(false)
    val prefsLoaded: StateFlow<Boolean> = _prefsLoaded.asStateFlow()

    init {
        player.connect()
        viewModelScope.launch { catalogRepo.loadCachedThenRefresh() }
        viewModelScope.launch {
            catalogRepo.state.collect { state ->
                if (state.tracks.isNotEmpty()) player.updateLibrary(state.tracks + _localTracks.value)
            }
        }
        viewModelScope.launch {
            val initial = prefsRepo.preferences.first()
            _prefsLoaded.value = true
            player.restoreModes(initial.shuffleEnabled, RepeatMode.fromPref(initial.repeatMode))
            appCtx.desiredLauncherIcon = if (initial.syncLauncherIcon) initial.themeSkin else initial.launcherIconSkin
        }
        viewModelScope.launch {
            if (LocalMusicScanner.hasPermission(appCtx)) {
                scanLocalMusic(silent = true)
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

    fun postMessage(text: String) { _message.value = text }

    fun markSplashFinished() { _showSplash.value = false }

    fun play(track: Track, queue: List<Track>) = player.playTrack(track, queue)

    fun enqueue(track: Track) {
        val added = player.enqueueTrack(track)
        _message.value = if (added) "已加入播放队列：${track.title}" else "已在播放队列中"
    }

    fun toggleFavorite(trackId: String) {
        viewModelScope.launch { prefsRepo.toggleFavorite(trackId) }
    }

    fun setPlayerVisualMode(mode: PlayerVisualMode) {
        viewModelScope.launch { prefsRepo.setPlayerVisualMode(mode) }
    }

    fun setThemeSkin(skin: ThemeSkin) {
        viewModelScope.launch {
            val current = prefsRepo.preferences.first()
            prefsRepo.setThemeSkin(skin)
            if (current.syncLauncherIcon) {
                appCtx.desiredLauncherIcon = skin
                prefsRepo.setLauncherIconSkin(skin)
                if (AppIconManager.hasPendingChange(appCtx, skin)) {
                    _message.value = "主题已切换，返回桌面后图标将自动更新"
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

    // ---- 自定义歌单 ----

    fun createPlaylist(name: String, initialTrackId: String? = null) {
        viewModelScope.launch {
            val pl = prefsRepo.createPlaylist(name, initialTrackId)
            _message.value = if (initialTrackId != null) "已创建歌单「${pl.name}」并加入歌曲" else "已创建歌单「${pl.name}」"
        }
    }

    fun renamePlaylist(playlistId: String, newName: String) {
        viewModelScope.launch {
            prefsRepo.renamePlaylist(playlistId, newName)
            _message.value = "已重命名为「${newName.trim()}」"
        }
    }

    fun deletePlaylist(playlistId: String, name: String) {
        viewModelScope.launch {
            prefsRepo.deletePlaylist(playlistId)
            _message.value = "已删除歌单「$name」"
        }
    }

    fun addTrackToPlaylist(playlistId: String, playlistName: String, track: Track) {
        viewModelScope.launch {
            val added = prefsRepo.addTrackToPlaylist(playlistId, track.id)
            _message.value = if (added) "已加入歌单「$playlistName」" else "该歌曲已在「$playlistName」中"
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            prefsRepo.removeTrackFromPlaylist(playlistId, trackId)
            _message.value = "已从歌单移除"
        }
    }

    // ---- JSON 备份导入 / 导出 ----

    fun buildBackupJson(): String = BackupCodec.encode(prefs.value)

    fun importBackupJson(rawJson: String) {
        viewModelScope.launch {
            runCatching { BackupCodec.decode(rawJson) }
                .onSuccess { parsed ->
                    if (parsed.isEmpty) {
                        _message.value = "未在文件中识别到收藏、最近播放或歌单数据"
                    } else {
                        val (favAdded, plMerged, recentAdded) = prefsRepo.mergeBackup(parsed)
                        _message.value = "导入成功：新增收藏 $favAdded 首，合并歌单 $plMerged 个，补充最近播放 $recentAdded 条"
                    }
                }
                .onFailure { e ->
                    _message.value = "JSON 解析失败：${e.message ?: "格式无效"}"
                }
        }
    }

    // ---- 单曲离线缓存 ----

    fun toggleOfflineCache(track: Track) {
        if (LocalMusicScanner.isLocalTrack(track)) return
        if (offlineCacheManager.isCached(track.id)) {
            offlineCacheManager.delete(track.id)
            _message.value = "已删除离线缓存：${track.title}"
        } else {
            _message.value = "开始离线缓存：${track.title}"
            viewModelScope.launch {
                offlineCacheManager.download(track)
                    .onSuccess { _message.value = "离线缓存完成：${track.title}" }
                    .onFailure { e -> _message.value = "缓存失败：${e.message ?: "网络异常"}" }
            }
        }
    }

    fun clearOfflineAudioCache() {
        val count = offlineCacheManager.clearAll()
        _message.value = if (count > 0) "已清理 $count 首离线音频缓存" else "当前没有离线音频缓存"
    }

    // ---- 本机音乐扫描 ----

    fun scanLocalMusic(silent: Boolean = false) {
        if (_localScanning.value) return
        viewModelScope.launch {
            _localScanning.value = true
            val found = LocalMusicScanner.scan(appCtx)
            _localTracks.value = found
            player.updateLibrary(catalogRepo.state.value.tracks + found)
            _localScanning.value = false
            if (!silent) {
                _message.value = if (found.isEmpty()) "未扫描到符合条件的本机音乐（≥ 5 秒）" else "已扫描到 ${found.size} 首本机音乐"
            }
        }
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
