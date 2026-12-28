package com.ayer.starradio.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.ayer.starradio.StarRadioApplication
import android.os.SystemClock
import com.ayer.starradio.BuildConfig
import com.ayer.starradio.data.ApkDownloadProgress
import com.ayer.starradio.data.ApkUpdateInstaller
import com.ayer.starradio.data.AppUpdateChecker
import com.ayer.starradio.data.BackupCodec
import com.ayer.starradio.data.ReleaseInfo
import com.ayer.starradio.data.UpdateCheckResult
import com.ayer.starradio.playback.AudioEffectsManager
import com.ayer.starradio.playback.AudioPreset
import com.ayer.starradio.playback.PlaybackSpeed
import com.ayer.starradio.playback.SleepTimerMode
import com.ayer.starradio.playback.SleepTimerOption
import com.ayer.starradio.playback.SleepTimerState
import com.ayer.starradio.data.LibrarySortOrder
import com.ayer.starradio.data.LyricFontSize
import com.ayer.starradio.widget.StarRadioWidgetProvider
import android.media.MediaMetadataRetriever
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import com.ayer.starradio.data.CatalogRefreshResult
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

    // ---- 睡眠定时 ----
    private val _sleepTimer = MutableStateFlow(SleepTimerState())
    val sleepTimer: StateFlow<SleepTimerState> = _sleepTimer.asStateFlow()
    private val _sleepNowMs = MutableStateFlow(SystemClock.elapsedRealtime())
    /** 每秒刷新的单调时钟，用于显示剩余时间 */
    val sleepNowMs: StateFlow<Long> = _sleepNowMs.asStateFlow()
    private var sleepTicker: Job? = null

    // ---- 检查更新 ----
    private val updateChecker = AppUpdateChecker(BuildConfig.VERSION_NAME, context = app)
    private val apkInstaller = ApkUpdateInstaller(app)
    private val _updateChecking = MutableStateFlow(false)
    val updateChecking: StateFlow<Boolean> = _updateChecking.asStateFlow()
    private val _updateDialog = MutableStateFlow<ReleaseInfo?>(null)
    /** 非空时展示更新日志弹窗 */
    val updateDialog: StateFlow<ReleaseInfo?> = _updateDialog.asStateFlow()
    private val _updateDownloading = MutableStateFlow(false)
    val updateDownloading: StateFlow<Boolean> = _updateDownloading.asStateFlow()
    private val _updateDownloadProgress = MutableStateFlow(0f)
    val updateDownloadProgress: StateFlow<Float> = _updateDownloadProgress.asStateFlow()
    private var updateDownloadJob: Job? = null

    // ---- 整单离线缓存 ----
    data class PlaylistCacheProgress(val playlistId: String, val done: Int, val total: Int)
    private val _playlistCacheProgress = MutableStateFlow<PlaylistCacheProgress?>(null)
    val playlistCacheProgress: StateFlow<PlaylistCacheProgress?> = _playlistCacheProgress.asStateFlow()
    private var playlistCacheJob: Job? = null

    // ---- 时长索引（用于「时长」排序；线上曲目无元数据时长，按需从缓存文件或远端探测） ----
    private val _durations = MutableStateFlow<Map<String, Long>>(emptyMap())
    val durations: StateFlow<Map<String, Long>> = _durations.asStateFlow()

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
        // 倍速同步到播放器（服务侧也会从 DataStore 恢复，双保险）
        viewModelScope.launch {
            prefsRepo.preferences.map { it.playbackSpeed }.distinctUntilChanged().collect { sp ->
                player.setPlaybackSpeed(sp.value)
            }
        }
        viewModelScope.launch {
            prefsRepo.preferences.map { it.audioPreset }.distinctUntilChanged().collect { preset ->
                AudioEffectsManager.setPreset(preset)
            }
        }
        // 主题切换时同步桌面小组件配色
        viewModelScope.launch {
            prefsRepo.preferences.map { it.themeSkin }.distinctUntilChanged().collect { skin ->
                runCatching { StarRadioWidgetProvider.onThemeChanged(appCtx, skin) }
            }
        }
        // 新歌上架检测：仅在真正联网同步成功后（fromCache=false）比对
        viewModelScope.launch {
            catalogRepo.state.collect { state ->
                if (!state.fromCache && state.catalog != null && state.tracks.isNotEmpty()) {
                    runCatching { prefsRepo.syncKnownTracks(state.tracks.map { it.id }) }
                }
            }
        }
        // 「播完当前歌曲后停止」
        player.onNaturalTrackEnd = {
            if (_sleepTimer.value.mode == SleepTimerMode.END_OF_TRACK) {
                _sleepTimer.value = SleepTimerState()
                player.fadeOutAndPause()
                _message.value = "当前歌曲已播完，睡眠定时已暂停播放"
            }
        }
        // 启动后静默检查一次更新（失败不打扰）
        viewModelScope.launch {
            delay(2_500L)
            val result = updateChecker.check()
            if (result is UpdateCheckResult.UpdateAvailable) _updateDialog.value = result.release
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
            when (val result = catalogRepo.refresh()) {
                is CatalogRefreshResult.Success -> _message.value = result.message
                is CatalogRefreshResult.Failed -> {
                    val keptCache = catalogRepo.state.value.tracks.isNotEmpty()
                    _message.value = if (keptCache) {
                        "同步失败，已继续使用本地缓存：${result.reason}"
                    } else {
                        "同步失败：${result.reason}"
                    }
                }
            }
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
            runCatching { StarRadioWidgetProvider.onThemeChanged(appCtx, skin) }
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

    // ---- 1.2.0-beta1：检查更新 ----

    fun checkForUpdates() {
        if (_updateChecking.value) return
        viewModelScope.launch {
            _updateChecking.value = true
            when (val result = updateChecker.check()) {
                is UpdateCheckResult.UpdateAvailable -> _updateDialog.value = result.release
                is UpdateCheckResult.UpToDate -> _message.value = "当前已是最新版本 v" + BuildConfig.VERSION_NAME
                is UpdateCheckResult.Failed -> _message.value = "检查更新失败：" + result.reason
            }
            _updateChecking.value = false
        }
    }

    fun dismissUpdateDialog() {
        if (_updateDownloading.value) return
        _updateDialog.value = null
    }

    fun downloadAndInstallUpdate() {
        val release = _updateDialog.value ?: return
        if (release.apkUrl.isNullOrBlank()) {
            _message.value = "该版本没有可校验的 APK 直链，请稍后重试"
            return
        }
        if (_updateDownloading.value) return
        updateDownloadJob = viewModelScope.launch {
            _updateDownloading.value = true
            _updateDownloadProgress.value = 0f
            val result = apkInstaller.downloadAndVerify(release) { progress: ApkDownloadProgress ->
                _updateDownloadProgress.value = progress.fraction
            }
            _updateDownloading.value = false
            result.onSuccess { apk ->
                if (!apkInstaller.canRequestInstall()) {
                    runCatching { appCtx.startActivity(apkInstaller.unknownSourcesIntent()) }
                    _message.value = "请允许安装未知应用后，再次点击下载安装"
                    return@onSuccess
                }
                runCatching { appCtx.startActivity(apkInstaller.installIntent(apk)) }
                    .onSuccess {
                        _updateDialog.value = null
                        _message.value = "安装包校验通过，请确认系统安装"
                    }
                    .onFailure { e ->
                        _message.value = "无法打开安装器：${e.message ?: "未知错误"}"
                    }
            }.onFailure { e ->
                _message.value = "更新下载失败：${e.message ?: "网络异常"}"
            }
        }
    }

    // ---- 睡眠定时 ----

    fun setSleepTimer(option: SleepTimerOption) {
        sleepTicker?.cancel()
        val current = player.state.value.currentTrack?.id
        if (option == SleepTimerOption.END_OF_TRACK && current == null) {
            _message.value = "请先播放一首歌曲再设置「播完当前歌曲后停止」"
            return
        }
        val state = SleepTimerState.start(option, SystemClock.elapsedRealtime(), current)
        _sleepTimer.value = state
        _sleepNowMs.value = SystemClock.elapsedRealtime()
        when (state.mode) {
            SleepTimerMode.OFF -> _message.value = "睡眠定时已关闭"
            SleepTimerMode.END_OF_TRACK -> _message.value = "将在本曲结束后停止播放"
            SleepTimerMode.COUNTDOWN -> {
                _message.value = "睡眠定时已开启：" + option.label + "后暂停播放"
                sleepTicker = viewModelScope.launch {
                    while (isActive) {
                        val now = SystemClock.elapsedRealtime()
                        _sleepNowMs.value = now
                        val st = _sleepTimer.value
                        if (st.mode != SleepTimerMode.COUNTDOWN) break
                        if (st.isExpired(now)) {
                            _sleepTimer.value = SleepTimerState()
                            player.fadeOutAndPause()
                            _message.value = "睡眠定时结束，已暂停播放"
                            break
                        }
                        delay(1_000L)
                    }
                }
            }
        }
    }

    // ---- 倍速与音效 ----

    fun setPlaybackSpeed(speed: PlaybackSpeed) {
        player.setPlaybackSpeed(speed.value)
        viewModelScope.launch { prefsRepo.setPlaybackSpeed(speed) }
    }

    fun setAudioPreset(preset: AudioPreset) {
        AudioEffectsManager.setPreset(preset)
        viewModelScope.launch { prefsRepo.setAudioPreset(preset) }
    }

    // ---- 排序 / 歌词字号 / 新歌提示 ----

    fun setLibrarySortOrder(order: LibrarySortOrder) {
        viewModelScope.launch { prefsRepo.setLibrarySortOrder(order) }
        if (order == LibrarySortOrder.DURATION) probeDurations()
    }

    fun setLyricFontSize(size: LyricFontSize) {
        viewModelScope.launch { prefsRepo.setLyricFontSize(size) }
    }

    fun dismissNewTracksNotice() {
        viewModelScope.launch { prefsRepo.clearPendingNewTracks() }
    }

    /** 记录当前播放曲目的时长，供时长排序使用。 */
    fun noteDuration(trackId: String?, durationMs: Long) {
        if (trackId == null || durationMs <= 0L) return
        if (_durations.value[trackId] == durationMs) return
        _durations.value = _durations.value + (trackId to durationMs)
    }

    private var probing = false
    private fun probeDurations() {
        if (probing) return
        probing = true
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val all = catalogRepo.state.value.tracks + _localTracks.value
                for (t in all) {
                    if (t.durationMs != null || _durations.value.containsKey(t.id)) continue
                    val uri = offlineCacheManager.resolvePlaybackUri(t)
                    val d = runCatching {
                        val mmr = MediaMetadataRetriever()
                        try {
                            when {
                                uri.startsWith("file://") -> mmr.setDataSource(uri.removePrefix("file://"))
                                uri.startsWith("content://") -> mmr.setDataSource(appCtx, android.net.Uri.parse(uri))
                                else -> mmr.setDataSource(uri, emptyMap())
                            }
                            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()
                        } finally {
                            runCatching { mmr.release() }
                        }
                    }.getOrNull()
                    if (d != null && d > 0L) _durations.value = _durations.value + (t.id to d)
                }
            } finally {
                probing = false
            }
        }
    }

    // ---- 整单离线缓存 ----

    fun cachePlaylistOffline(playlistId: String, tracks: List<Track>) {
        if (playlistCacheJob?.isActive == true) {
            _message.value = "已有歌单正在离线缓存，请先等待或取消"
            return
        }
        val targets = tracks.filter {
            !LocalMusicScanner.isLocalTrack(it) && !offlineCacheManager.isCached(it.id)
        }
        if (targets.isEmpty()) {
            _message.value = "该歌单中的线上曲目已全部离线缓存"
            return
        }
        playlistCacheJob = viewModelScope.launch {
            var ok = 0
            var fail = 0
            _playlistCacheProgress.value = PlaylistCacheProgress(playlistId, 0, targets.size)
            try {
                targets.forEachIndexed { index, t ->
                    _playlistCacheProgress.value = PlaylistCacheProgress(playlistId, index, targets.size)
                    val r = offlineCacheManager.download(t)
                    if (r.isSuccess) ok++ else fail++
                }
                _message.value = if (fail == 0) "歌单离线缓存完成：$ok 首" else "歌单离线缓存完成：$ok 首成功，$fail 首失败"
            } finally {
                _playlistCacheProgress.value = null
            }
        }
    }

    fun cancelPlaylistCache() {
        playlistCacheJob?.cancel()
        playlistCacheJob = null
        _playlistCacheProgress.value = null
        _message.value = "已取消整单离线缓存"
    }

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
