package com.ayer.starradio.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayer.starradio.data.LocalMusicScanner
import com.ayer.starradio.data.LrcParser
import com.ayer.starradio.data.LyricLine
import com.ayer.starradio.data.LyricFontSize
import com.ayer.starradio.data.PlayerVisualMode
import com.ayer.starradio.playback.AudioPreset
import com.ayer.starradio.playback.PlaybackSpeed
import com.ayer.starradio.playback.SleepTimerOption
import com.ayer.starradio.playback.SleepTimerState
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Speed
import com.ayer.starradio.data.ThemeSkin
import com.ayer.starradio.playback.PlaybackUiState
import com.ayer.starradio.playback.RepeatMode
import com.ayer.starradio.ui.LyricsUiState
import com.ayer.starradio.ui.theme.StarTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 正在播放页专用高对比度配色：
 * 无论常态还是斯蕾缇娅主题，全屏播放页都采用深色高饱和氛围遮罩 + 纯白前景文字 + 封面主色流光，
 * 避免浅色主题下出现白底白字或封面发白过曝。
 */
private data class NowPlayingColors(
    val base: Color,
    val scrimTop: Color,
    val scrimMid: Color,
    val scrimBottom: Color,
    val glow: Color,
    val activeAccent: Color,
    val activeTranslation: Color,
    val favorite: Color,
    val playGlyph: Color,
)

private val DefaultNowPlayingColors = NowPlayingColors(
    base = Color(0xFF0A1426),
    scrimTop = Color(0xA6071124),
    scrimMid = Color(0xBF0B1830),
    scrimBottom = Color(0xE8060E1F),
    glow = Color(0x305EA2FF),
    activeAccent = Color(0xFF7EC8FF),
    activeTranslation = Color(0xFFD0EAFF),
    favorite = Color(0xFFFF6B8A),
    playGlyph = Color(0xFF0B1730),
)

private val SletiaNowPlayingColors = NowPlayingColors(
    base = Color(0xFF140B29),
    scrimTop = Color(0xAD1A0E36),
    scrimMid = Color(0xC4201242),
    scrimBottom = Color(0xED120826),
    glow = Color(0x38C7B4FF),
    activeAccent = Color(0xFFE0D1FF),
    activeTranslation = Color(0xFFFFC2D0),
    favorite = Color(0xFFFF5C7C),
    playGlyph = Color(0xFF231144),
)

private val InactiveControl = Color.White.copy(alpha = 0.62f)

private fun Modifier.dragToDismiss(
    onDragDelta: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onDragCancel: () -> Unit,
): Modifier = pointerInput(Unit) {
    val velocity = VelocityTracker()
    detectVerticalDragGestures(
        onDragStart = { velocity.resetTracking() },
        onVerticalDrag = { change, dragAmount ->
            change.consume()
            velocity.addPosition(change.uptimeMillis, change.position)
            onDragDelta(dragAmount)
        },
        onDragEnd = { onDragEnd(velocity.calculateVelocity().y) },
        onDragCancel = onDragCancel,
    )
}

/**
 * 全屏正在播放页：
 * - 封面 / 黑胶唱片 / 歌词一键切换，播放视图模式持久化；
 * - 预模糊 64×64 封面缓存 + 封面主色流光平滑过渡，零逐帧 GPU 模糊；
 * - 支持直接收藏、加入自定义歌单、单曲离线缓存与播放队列切换。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    state: PlaybackUiState,
    lyrics: LyricsUiState,
    visualMode: PlayerVisualMode,
    isFavorite: Boolean,
    isOfflineCached: Boolean,
    isDownloading: Boolean,
    progress: () -> Float,
    containerHeightPx: Float,
    onDragDelta: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onDragCancel: () -> Unit,
    onDismiss: () -> Unit,
    onSelectVisualMode: (PlayerVisualMode) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleOfflineCache: () -> Unit,
    onPlayQueueItem: (Int) -> Unit,
    sleepTimer: SleepTimerState = SleepTimerState(),
    sleepNowMs: Long = 0L,
    playbackSpeed: PlaybackSpeed = PlaybackSpeed.X100,
    audioPreset: AudioPreset = AudioPreset.STANDARD,
    lyricFontSize: LyricFontSize = LyricFontSize.STANDARD,
    onSetSleepTimer: (SleepTimerOption) -> Unit = {},
    onSetPlaybackSpeed: (PlaybackSpeed) -> Unit = {},
    onSetAudioPreset: (AudioPreset) -> Unit = {},
    onCycleLyricFontSize: () -> Unit = {},
    onShowMessage: (String) -> Unit = {},
) {
    val track = state.currentTrack ?: return
    val palette = StarTheme.palette
    val npc = if (palette.skin == ThemeSkin.SLETIA) SletiaNowPlayingColors else DefaultNowPlayingColors
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }
    var showSpeedEffects by remember { mutableStateOf(false) }
    var shareAnchor by remember { mutableStateOf<Int?>(null) }
    var showShare by remember { mutableStateOf(false) }
    val blockThrough = remember { MutableInteractionSource() }
    val sheetShape = remember { RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) }
    val isLocal = LocalMusicScanner.isLocalTrack(track)

    // 预模糊 64×64 缓存图 + 封面提取主色/点缀色
    val backdropContext = LocalContext.current
    val coverUrl = track.coverUrl
    var backdrop by remember(coverUrl) { mutableStateOf(BlurredBackdropCache.peekBackdrop(coverUrl)) }
    LaunchedEffect(coverUrl) {
        if (backdrop == null && !coverUrl.isNullOrBlank()) {
            backdrop = BlurredBackdropCache.getBackdrop(backdropContext, coverUrl)
        }
    }

    val auraPrimary by animateColorAsState(
        targetValue = backdrop?.primaryColor ?: npc.base,
        animationSpec = tween(480),
        label = "auraPrimary",
    )
    val auraAccent by animateColorAsState(
        targetValue = backdrop?.accentColor ?: npc.activeAccent,
        animationSpec = tween(480),
        label = "auraAccent",
    )

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer {
                val p = progress().coerceIn(0f, 1f)
                translationY = (1f - p) * containerHeightPx
                shape = sheetShape
                clip = p < 0.995f
                alpha = (p * 3.2f).coerceIn(0f, 1f)
            }
            .background(npc.base)
            .clickable(interactionSource = blockThrough, indication = null, onClick = {}),
    ) {
        // 1. 预模糊 64×64 封面拉伸铺满（零逐帧模糊开销）
        val blurred = backdrop?.bitmap
        if (blurred != null) {
            Image(
                bitmap = blurred,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize().scale(1.15f),
            )
        }
        // 2. 封面主色流光渐变层（随切歌平滑过渡）
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0.0f to auraPrimary.copy(alpha = 0.56f),
                    0.48f to auraAccent.copy(alpha = 0.24f),
                    1.0f to npc.base.copy(alpha = 0.78f),
                ),
            ),
        )
        // 3. 深色压暗保护遮罩：保证白色文字与控件在任何亮色封面下都清晰高对比
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(npc.scrimTop, npc.scrimMid, npc.scrimBottom)),
            ),
        )
        // 4. 顶部轻柔流光点缀
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to auraAccent.copy(alpha = 0.22f), 0.42f to Color.Transparent),
            ),
        )

        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 顶部拖拽手柄 + 视图切换胶囊（封面 / 黑胶）+ 歌词切换按钮
            Column(
                Modifier
                    .fillMaxWidth()
                    .dragToDismiss(onDragDelta, onDragEnd, onDragCancel),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(6.dp))
                Box(
                    Modifier
                        .width(38.dp)
                        .height(5.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.38f)),
                )
                Row(
                    Modifier.fillMaxWidth().padding(top = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "收起", tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        VisualModePill(
                            visualMode = visualMode,
                            showLyrics = showLyrics,
                            activeAccent = npc.activeAccent,
                            onSelectCover = {
                                showLyrics = false
                                onSelectVisualMode(PlayerVisualMode.COVER)
                            },
                            onSelectVinyl = {
                                showLyrics = false
                                onSelectVisualMode(PlayerVisualMode.VINYL)
                            },
                        )
                    }
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .then(if (showLyrics) Modifier.background(npc.activeAccent.copy(alpha = 0.24f)) else Modifier)
                            .clickable { showLyrics = !showLyrics },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Lyrics,
                            contentDescription = if (showLyrics) "返回封面" else "歌词",
                            tint = if (showLyrics) npc.activeAccent else Color.White,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 视觉区：方形封面 / 黑胶唱片 / 同步歌词
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(if (!showLyrics) Modifier.dragToDismiss(onDragDelta, onDragEnd, onDragCancel) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    showLyrics -> {
                        Box(Modifier.fillMaxSize()) {
                            LyricsPanel(
                                lyrics = lyrics,
                                positionMs = state.positionMs,
                                hasLyrics = track.hasLyrics,
                                onSeek = onSeek,
                                activeTranslation = npc.activeTranslation,
                                fontScale = lyricFontSize.scale,
                                onLongPressLine = { index ->
                                    shareAnchor = index
                                    showShare = true
                                },
                                modifier = Modifier.fillMaxSize(),
                            )
                            // 歌词面板右上角：字号切换 + 歌词卡片分享
                            Row(
                                Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(top = 2.dp, end = 2.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(Color.White.copy(alpha = 0.10f))
                                    .padding(horizontal = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .clickable(onClick = onCycleLyricFontSize)
                                        .padding(horizontal = 8.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Rounded.FormatSize, contentDescription = "歌词字号", tint = Color.White, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(3.dp))
                                    Text(lyricFontSize.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                                if (lyrics.lines.isNotEmpty()) {
                                    Box(
                                        Modifier
                                            .clip(CircleShape)
                                            .clickable {
                                                shareAnchor = null
                                                showShare = true
                                            }
                                            .padding(6.dp),
                                    ) {
                                        Icon(Icons.Rounded.IosShare, contentDescription = "歌词卡片 / 分享", tint = Color.White, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                    visualMode == PlayerVisualMode.VINYL -> {
                        VinylTurntable(
                            coverUrl = track.coverUrl,
                            isPlaying = state.isPlaying,
                            accentColor = auraAccent,
                            modifier = Modifier
                                .fillMaxWidth(0.94f)
                                .graphicsLayer {
                                    val p = progress().coerceIn(0f, 1f)
                                    val s = 0.88f + 0.12f * p
                                    scaleX = s
                                    scaleY = s
                                    translationY = (1f - p) * 24.dp.toPx()
                                },
                        )
                    }
                    else -> {
                        CoverArt(
                            track.coverUrl,
                            Modifier
                                .fillMaxWidth(0.92f)
                                .aspectRatio(1f)
                                .graphicsLayer {
                                    val p = progress().coerceIn(0f, 1f)
                                    val s = 0.88f + 0.12f * p
                                    scaleX = s
                                    scaleY = s
                                    translationY = (1f - p) * 24.dp.toPx()
                                }
                                .shadow(28.dp, RoundedCornerShape(24.dp)),
                            corner = 24.dp,
                        )
                    }
                }
            }

            Spacer(Modifier.height(18.dp))

            // 歌名 + 快捷操作（加入歌单 / 离线缓存 / 收藏）
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(track.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · "),
                        color = Color.White.copy(alpha = 0.74f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                if (!isLocal) {
                    IconButton(onClick = onToggleOfflineCache, enabled = !isDownloading) {
                        when {
                            isDownloading -> CircularProgressIndicator(Modifier.size(20.dp), color = npc.activeAccent, strokeWidth = 2.2.dp)
                            isOfflineCached -> Icon(Icons.Rounded.OfflinePin, contentDescription = "已离线缓存（点击删除）", tint = npc.activeAccent, modifier = Modifier.size(25.dp))
                            else -> Icon(Icons.Rounded.DownloadForOffline, contentDescription = "离线缓存", tint = Color.White.copy(alpha = 0.82f), modifier = Modifier.size(25.dp))
                        }
                    }
                }
                IconButton(onClick = onAddToPlaylist) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = "加入歌单", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(26.dp))
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isFavorite) "取消收藏" else "收藏",
                        tint = if (isFavorite) npc.favorite else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(26.dp),
                    )
                }
            }

            Spacer(Modifier.height(10.dp))
            AppleMusicSeekSection(state = state, onSeek = onSeek)
            Spacer(Modifier.height(8.dp))

            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ToggleControl(
                    active = state.shuffleEnabled,
                    activeColor = npc.activeAccent,
                    onClick = onToggleShuffle,
                ) { tint ->
                    Icon(Icons.Rounded.Shuffle, contentDescription = "随机播放", tint = tint)
                }
                IconButton(onClick = onPrev) {
                    Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = Color.White, modifier = Modifier.size(42.dp))
                }
                Box(
                    Modifier
                        .size(76.dp)
                        .shadow(14.dp, CircleShape)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.95f))
                        .clickable(onClick = onTogglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    if (state.buffering) {
                        CircularProgressIndicator(Modifier.size(32.dp), color = npc.playGlyph, strokeWidth = 3.dp)
                    } else {
                        val showPause = state.playWhenReady
                        Icon(
                            if (showPause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            contentDescription = if (showPause) "暂停" else "播放",
                            tint = npc.playGlyph,
                            modifier = Modifier.size(42.dp),
                        )
                    }
                }
                IconButton(onClick = onNext) {
                    Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = Color.White, modifier = Modifier.size(42.dp))
                }
                ToggleControl(
                    active = state.repeatMode != RepeatMode.OFF,
                    activeColor = npc.activeAccent,
                    onClick = onCycleRepeat,
                ) { tint ->
                    Icon(
                        if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                        contentDescription = when (state.repeatMode) { RepeatMode.OFF -> "循环：关闭"; RepeatMode.ALL -> "循环：全部"; RepeatMode.ONE -> "循环：单曲" },
                        tint = tint,
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Text(
                "播放队列 · " + state.queue.size + " 首",
                color = Color.White.copy(alpha = 0.8f),
                fontSize = 13.sp,
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.10f))
                    .clickable { showQueue = true }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            )
            Spacer(Modifier.height(8.dp))
            // 快捷操作区：睡眠定时 + 倍速与音效
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                val sleepText = SleepTimerState.describe(sleepTimer, sleepNowMs)
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (sleepTimer.isActive) npc.activeAccent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.10f))
                        .clickable { showSleepTimer = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Bedtime, contentDescription = "睡眠定时", tint = if (sleepTimer.isActive) npc.activeAccent else Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(sleepText ?: "睡眠定时", color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.10f))
                        .clickable { showSpeedEffects = true }
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Speed, contentDescription = "倍速与音效", tint = Color.White.copy(alpha = 0.85f), modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(
                        "倍速与音效 · " + playbackSpeed.label + (if (audioPreset != AudioPreset.STANDARD) " · " + audioPreset.label else ""),
                        color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }
    }

    if (showSleepTimer) {
        SleepTimerSheet(state = sleepTimer, nowMs = sleepNowMs, onSelect = onSetSleepTimer, onDismiss = { showSleepTimer = false })
    }
    if (showSpeedEffects) {
        SpeedAndEffectsSheet(
            speed = playbackSpeed,
            preset = audioPreset,
            onSelectSpeed = onSetPlaybackSpeed,
            onSelectPreset = onSetAudioPreset,
            onDismiss = { showSpeedEffects = false },
        )
    }
    if (showShare && lyrics.lines.isNotEmpty()) {
        val initial = remember(shareAnchor, lyrics.lines) {
            val anchor = shareAnchor
            if (anchor != null) setOf(anchor) else LyricShareFormatter.defaultSelection(
                lyrics.lines,
                LrcParser.currentIndex(lyrics.lines, state.positionMs + 250L),
            )
        }
        LyricShareDialog(
            track = track,
            lines = lyrics.lines,
            initialSelection = initial,
            onMessage = onShowMessage,
            onDismiss = { showShare = false },
        )
    }

    if (showQueue) {
        ModalBottomSheet(
            onDismissRequest = { showQueue = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = palette.backgroundMid,
        ) {
            Text("播放队列", color = palette.onBackground, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
            LazyColumn(contentPadding = PaddingValues(bottom = 32.dp, start = 8.dp, end = 8.dp)) {
                itemsIndexed(state.queue) { index, t ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onPlayQueueItem(index) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverArt(t.coverUrl, Modifier.size(42.dp), corner = 10.dp)
                        Spacer(Modifier.width(12.dp))
                        Text(
                            t.title,
                            color = if (t.id == track.id) palette.accent else palette.onBackground,
                            fontSize = 15.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun VisualModePill(
    visualMode: PlayerVisualMode,
    showLyrics: Boolean,
    activeAccent: Color,
    onSelectCover: () -> Unit,
    onSelectVinyl: () -> Unit,
) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.12f))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val coverActive = !showLyrics && visualMode == PlayerVisualMode.COVER
        val vinylActive = !showLyrics && visualMode == PlayerVisualMode.VINYL
        Text(
            "封面",
            color = if (coverActive) Color.White else Color.White.copy(alpha = 0.68f),
            fontSize = 12.sp,
            fontWeight = if (coverActive) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (coverActive) activeAccent.copy(alpha = 0.34f) else Color.Transparent)
                .clickable(onClick = onSelectCover)
                .padding(horizontal = 12.dp, vertical = 5.dp),
        )
        Text(
            "黑胶",
            color = if (vinylActive) Color.White else Color.White.copy(alpha = 0.68f),
            fontSize = 12.sp,
            fontWeight = if (vinylActive) FontWeight.SemiBold else FontWeight.Medium,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (vinylActive) activeAccent.copy(alpha = 0.34f) else Color.Transparent)
                .clickable(onClick = onSelectVinyl)
                .padding(horizontal = 12.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun ToggleControl(
    active: Boolean,
    activeColor: Color,
    onClick: () -> Unit,
    content: @Composable (Color) -> Unit,
) {
    Box(
        Modifier
            .size(44.dp)
            .clip(CircleShape)
            .then(if (active) Modifier.background(activeColor.copy(alpha = 0.22f)) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        content(if (active) activeColor else InactiveControl)
    }
}

@Composable
private fun AppleMusicSeekSection(state: PlaybackUiState, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val shownProgress = if (dragging) dragValue else state.progress
    val tabular = LocalTextStyle.current.copy(fontFeatureSettings = "tnum")
    Column(Modifier.fillMaxWidth()) {
        AppleMusicProgressBar(
            progress = shownProgress,
            enabled = state.durationMs > 0,
            onScrubStart = { dragging = true },
            onScrub = { dragValue = it },
            onScrubFinished = { f ->
                if (state.durationMs > 0) onSeek((f * state.durationMs).toLong())
                dragging = false
            },
            onScrubCancel = { dragging = false },
        )
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            val pos = if (dragging && state.durationMs > 0) (dragValue * state.durationMs).toLong() else state.positionMs
            Text(formatTime(pos), color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, style = tabular)
            Text(
                if (state.durationMs > 0) formatTime(state.durationMs) else "--:--",
                color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, style = tabular,
            )
        }
    }
}

/** 歌词区：直接浮在深色氛围背景上，上下边缘柔和渐隐。 */
@Composable
fun LyricsPanel(
    lyrics: LyricsUiState,
    positionMs: Long,
    hasLyrics: Boolean,
    onSeek: (Long) -> Unit,
    activeTranslation: Color,
    modifier: Modifier = Modifier,
    fontScale: Float = 1f,
    onLongPressLine: (Int) -> Unit = {},
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            lyrics.loading -> CircularProgressIndicator(color = Color.White)
            !hasLyrics || lyrics.lines.isEmpty() -> Text("这首歌暂无同步歌词", color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp)
            else -> SyncedLyrics(
                lines = lyrics.lines,
                positionMs = positionMs,
                onSeek = onSeek,
                translationColor = activeTranslation,
                fontScale = fontScale,
                onLongPressLine = onLongPressLine,
            )
        }
    }
}

@Composable
@kotlin.OptIn(ExperimentalFoundationApi::class)
private fun SyncedLyrics(
    lines: List<LyricLine>,
    positionMs: Long,
    onSeek: (Long) -> Unit,
    translationColor: Color,
    fontScale: Float = 1f,
    onLongPressLine: (Int) -> Unit = {},
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // +250ms 视觉提前量，抵消音频管线与高亮/滚动动画延迟，让歌词卡在开口节拍上
    val current = LrcParser.currentIndex(lines, positionMs + 250L)

    var isUserDragging by remember { mutableStateOf(false) }
    var pauseAutoScroll by remember { mutableStateOf(false) }
    var hasInitialScrolled by remember(lines) { mutableStateOf(false) }
    var resumeJob by remember { mutableStateOf<Job?>(null) }

    LaunchedEffect(listState.interactionSource) {
        listState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> {
                    resumeJob?.cancel()
                    isUserDragging = true
                    pauseAutoScroll = true
                }
                is DragInteraction.Stop, is DragInteraction.Cancel -> {
                    isUserDragging = false
                    resumeJob?.cancel()
                    resumeJob = scope.launch {
                        delay(3_000L)
                        pauseAutoScroll = false
                    }
                }
            }
        }
    }

    LaunchedEffect(current, lines, isUserDragging, pauseAutoScroll) {
        if (current !in lines.indices) {
            hasInitialScrolled = true
            return@LaunchedEffect
        }
        if (!hasInitialScrolled) {
            hasInitialScrolled = true
            listState.scrollToItem(index = current, scrollOffset = 0)
        } else if (!isUserDragging && !pauseAutoScroll) {
            listState.animateScrollToItem(index = current, scrollOffset = 0)
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val topPad = maxHeight * 0.36f
        val bottomPad = maxHeight * 0.45f
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.14f to Color.Black,
                            0.86f to Color.Black,
                            1f to Color.Transparent,
                        ),
                        blendMode = BlendMode.DstIn,
                    )
                },
            contentPadding = PaddingValues(top = topPad, bottom = bottomPad, start = 8.dp, end = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            itemsIndexed(lines, key = { idx, line -> line.timeMs.toString() + "_" + idx }) { index, line ->
                val active = index == current
                val color by animateColorAsState(if (active) Color.White else Color.White.copy(alpha = 0.42f), animationSpec = tween(120), label = "lyricColor")
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .combinedClickable(
                            onLongClick = { onLongPressLine(index) },
                            onClick = {
                            resumeJob?.cancel()
                            isUserDragging = false
                            pauseAutoScroll = false
                            onSeek(line.timeMs)
                            scope.launch { listState.animateScrollToItem(index = index, scrollOffset = 0) }
                            },
                        )
                        .padding(vertical = 2.dp),
                ) {
                    if (line.text.isNotBlank()) {
                        Text(
                            line.text,
                            color = color,
                            fontSize = (if (active) 25.sp else 20.sp) * fontScale,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                            lineHeight = (if (active) 32.sp else 27.sp) * fontScale,
                        )
                    }
                    if (!line.translation.isNullOrBlank()) {
                        Text(
                            line.translation,
                            color = if (active) translationColor else Color.White.copy(alpha = 0.30f),
                            fontSize = (if (active) 16.sp else 14.sp) * fontScale,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}
