package com.ayer.starradio.playback

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.ayer.starradio.data.RepeatModePref
import com.ayer.starradio.data.Track
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class RepeatMode { OFF, ALL, ONE;
    fun next(): RepeatMode = when (this) { OFF -> ALL; ALL -> ONE; ONE -> OFF }
    fun toPref(): RepeatModePref = RepeatModePref.valueOf(name)
    companion object { fun fromPref(p: RepeatModePref) = valueOf(p.name) }
}

data class PlaybackUiState(
    val connected: Boolean = false,
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val playWhenReady: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val bufferedMs: Long = 0L,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val shuffleEnabled: Boolean = false,
    val buffering: Boolean = false,
    val error: String? = null,
) {
    val hasTrack: Boolean get() = currentTrack != null
    val progress: Float get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
}

/** UI 侧播放控制器：通过 MediaController 连接 [StarRadioPlaybackService]，自动优先命中本地离线缓存。 */
class PlayerController(
    private val context: Context,
    private val uriResolver: (Track) -> String = { it.audioUrl },
) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var controller: MediaController? = null
    private var ticker: Job? = null

    /** 曲库：mediaId -> Track，用于把 MediaItem 还原为 Track */
    private var library: Map<String, Track> = emptyMap()

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()

    /** 每次开始播放一首新歌时发出其 trackId（用于记录最近播放） */
    private val _playEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val playEvents: SharedFlow<String> = _playEvents.asSharedFlow()

    private var pendingRestore: Pair<Boolean, RepeatMode>? = null
    private var pendingSpeed: Float? = null

    /** 曲目自然播放结束（自动切歌 / 单曲循环重播 / 队列播完）时回调，用于「播完当前歌曲后停止」 */
    var onNaturalTrackEnd: (() -> Unit)? = null

    private val listener = object : Player.Listener {
        override fun onEvents(player: Player, events: Player.Events) = syncState()
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            mediaItem?.mediaId?.let { _playEvents.tryEmit(it) }
        }
        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) onNaturalTrackEnd?.invoke()
        }
        override fun onPositionDiscontinuity(
            oldPosition: Player.PositionInfo,
            newPosition: Player.PositionInfo,
            reason: Int,
        ) {
            if (reason == Player.DISCONTINUITY_REASON_AUTO_TRANSITION) onNaturalTrackEnd?.invoke()
        }
        override fun onPlayerError(error: PlaybackException) {
            _state.value = _state.value.copy(error = "播放失败：${error.errorCodeName}")
        }
    }

    fun connect() {
        if (controllerFuture != null) return
        val token = SessionToken(context, ComponentName(context, StarRadioPlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching { future.get() }.onSuccess { c ->
                controller = c
                c.addListener(listener)
                pendingRestore?.let { (shuffle, repeat) ->
                    c.shuffleModeEnabled = shuffle
                    c.repeatMode = repeat.toPlayer()
                    pendingRestore = null
                }
                pendingSpeed?.let { sp ->
                    runCatching { c.setPlaybackSpeed(sp) }
                    pendingSpeed = null
                }
                syncState()
                startTicker()
            }.onFailure {
                _state.value = _state.value.copy(error = "无法连接播放服务")
            }
        }, ContextCompat.getMainExecutor(context))
    }

    fun release() {
        ticker?.cancel()
        controller?.removeListener(listener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controller = null
        controllerFuture = null
    }

    /** 曲库更新后刷新映射，并补全当前曲目信息。 */
    fun updateLibrary(tracks: List<Track>) {
        library = library + tracks.associateBy { it.id }
        syncState()
    }

    fun restoreModes(shuffle: Boolean, repeat: RepeatMode) {
        val c = controller
        if (c == null) pendingRestore = shuffle to repeat
        else { c.shuffleModeEnabled = shuffle; c.repeatMode = repeat.toPlayer() }
    }

    fun playTrack(track: Track, queue: List<Track>) {
        val c = controller ?: return
        val q = (if (queue.any { it.id == track.id }) queue else listOf(track) + queue).distinctBy { it.id }
        library = library + q.associateBy { it.id }
        val items = q.map { it.toMediaItem() }
        val index = q.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        if (c.currentMediaItem?.mediaId == track.id && c.mediaItemCount == items.size) {
            if (!c.isPlaying) { if (c.playbackState == Player.STATE_ENDED) c.seekTo(0); c.prepare(); c.play() }
            return
        }
        c.setMediaItems(items, index, 0L)
        c.prepare()
        c.play()
    }

    /** 将单曲追加到当前播放队列（若队列为空则直接准备播放）。 */
    fun enqueueTrack(track: Track): Boolean {
        val c = controller ?: return false
        library = library + (track.id to track)
        for (i in 0 until c.mediaItemCount) {
            if (c.getMediaItemAt(i).mediaId == track.id) return false
        }
        c.addMediaItem(track.toMediaItem())
        if (c.mediaItemCount == 1) {
            c.prepare()
        }
        syncState()
        return true
    }

    fun playQueueItem(index: Int) {
        val c = controller ?: return
        if (index in 0 until c.mediaItemCount) { c.seekTo(index, 0L); c.prepare(); c.play() }
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.playWhenReady && c.playbackState != Player.STATE_ENDED) {
            c.pause()
        } else {
            if (c.playbackState == Player.STATE_IDLE) c.prepare()
            if (c.playbackState == Player.STATE_ENDED) c.seekTo(c.currentMediaItemIndex, 0L)
            c.play()
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
        syncState()
    }

    fun skipNext() {
        val c = controller ?: return
        if (c.hasNextMediaItem()) c.seekToNextMediaItem()
        else if (c.mediaItemCount > 0) c.seekTo(0, 0L)
    }

    /** 播放超过 3 秒则回到开头，否则切到上一首。 */
    fun skipPrev() {
        val c = controller ?: return
        if (c.currentPosition > 3_000L || !c.hasPreviousMediaItem()) c.seekTo(0L)
        else c.seekToPreviousMediaItem()
    }

    fun toggleShuffle() {
        val c = controller ?: return
        c.shuffleModeEnabled = !c.shuffleModeEnabled
    }

    fun cycleRepeatMode() {
        val c = controller ?: return
        c.repeatMode = c.repeatMode.toRepeat().next().toPlayer()
    }

    /** 设置播放倍速（Media3 会同步调整音调保持，位置时钟按倍速推进，歌词仍与 currentPosition 对齐）。 */
    fun setPlaybackSpeed(speed: Float) {
        val c = controller
        if (c == null) {
            pendingSpeed = speed
            return
        }
        runCatching { c.setPlaybackSpeed(speed) }
    }

    /** 当前是否正在播放或准备播放 */
    fun isActivePlayback(): Boolean = controller?.playWhenReady == true

    /** 平滑暂停：先在约 600ms 内把音量渐弱，再暂停并恢复音量。 */
    fun fadeOutAndPause(durationMs: Long = 600L) {
        val c = controller ?: return
        scope.launch {
            val steps = 12
            val original = runCatching { c.volume }.getOrDefault(1f)
            try {
                for (i in steps - 1 downTo 0) {
                    c.volume = original * i / steps
                    delay(durationMs / steps)
                }
                c.pause()
            } finally {
                c.volume = original
            }
        }
    }

    fun clearError() { _state.value = _state.value.copy(error = null) }

    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                val c = controller
                if (c != null && (c.isPlaying || c.playbackState == Player.STATE_BUFFERING)) syncPosition()
                delay(80L)
            }
        }
    }

    private fun syncPosition() {
        val c = controller ?: return
        val cur = _state.value
        val pos = c.currentPosition.coerceAtLeast(0L)
        val dur = c.duration.coerceAtLeast(0L)
        val buf = c.bufferedPosition.coerceAtLeast(0L)
        if (pos != cur.positionMs || dur != cur.durationMs || buf != cur.bufferedMs) {
            _state.value = cur.copy(positionMs = pos, durationMs = dur, bufferedMs = buf)
        }
    }

    private fun syncState() {
        val c = controller ?: return
        val queue = (0 until c.mediaItemCount).mapNotNull { resolve(c.getMediaItemAt(it)) }
        val current = c.currentMediaItem?.let { resolve(it) }
        _state.value = _state.value.copy(
            connected = true,
            currentTrack = current,
            isPlaying = c.isPlaying,
            playWhenReady = c.playWhenReady,
            positionMs = c.currentPosition.coerceAtLeast(0L),
            durationMs = c.duration.coerceAtLeast(0L),
            bufferedMs = c.bufferedPosition.coerceAtLeast(0L),
            queue = queue,
            currentIndex = c.currentMediaItemIndex,
            repeatMode = c.repeatMode.toRepeat(),
            shuffleEnabled = c.shuffleModeEnabled,
            buffering = c.playbackState == Player.STATE_BUFFERING,
        )
    }

    private fun resolve(item: MediaItem): Track? {
        library[item.mediaId]?.let { return it }
        val uri = item.localConfiguration?.uri?.toString() ?: return null
        val md = item.mediaMetadata
        return Track(
            id = item.mediaId,
            title = md.title?.toString() ?: "未知曲目",
            artist = md.artist?.toString() ?: "",
            album = md.albumTitle?.toString() ?: "",
            audioUrl = uri,
            coverUrl = md.artworkUri?.toString(),
            lyrics = com.ayer.starradio.data.LyricsSource.None,
            publishedAt = null,
            updatedAt = null,
            audioBytes = null,
            audioMime = null,
        )
    }

    private fun Track.toMediaItem(): MediaItem = MediaItem.Builder()
        .setMediaId(id)
        .setUri(uriResolver(this))
        .setMediaMetadata(
            MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setAlbumTitle(album.ifBlank { null })
                .setArtworkUri(coverUrl?.let { Uri.parse(it) })
                .setIsPlayable(true)
                .build(),
        )
        .build()

    private fun Int.toRepeat(): RepeatMode = when (this) {
        Player.REPEAT_MODE_ALL -> RepeatMode.ALL
        Player.REPEAT_MODE_ONE -> RepeatMode.ONE
        else -> RepeatMode.OFF
    }

    private fun RepeatMode.toPlayer(): Int = when (this) {
        RepeatMode.ALL -> Player.REPEAT_MODE_ALL
        RepeatMode.ONE -> Player.REPEAT_MODE_ONE
        RepeatMode.OFF -> Player.REPEAT_MODE_OFF
    }
}
