package com.ayer.starradio.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.Job
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayer.starradio.data.LrcParser
import com.ayer.starradio.data.LyricLine
import com.ayer.starradio.data.ThemeSkin
import com.ayer.starradio.playback.PlaybackUiState
import com.ayer.starradio.playback.RepeatMode
import com.ayer.starradio.ui.LyricsUiState
import com.ayer.starradio.ui.theme.StarTheme

/** 正在播放 / 歌词页专用的深色氛围配色：无论应用是浅色还是深色主题，这里始终保持深色高对比。 */
private data class NowPlayingColors(
    val scrimTop: Color,
    val scrimMid: Color,
    val scrimBottom: Color,
    val base: Color,
    val glow: Color,
    val activeAccent: Color,
    val activeTranslation: Color,
    val playGlyph: Color,
    val favorite: Color,
)

private val DefaultNowPlayingColors = NowPlayingColors(
    scrimTop = Color(0xFF101E38).copy(alpha = 0.68f),
    scrimMid = Color(0xFF0C172E).copy(alpha = 0.78f),
    scrimBottom = Color(0xFF081124).copy(alpha = 0.88f),
    base = Color(0xFF081124),
    glow = Color(0xFF5AA9FF).copy(alpha = 0.16f),
    activeAccent = Color(0xFF7CC4FF),
    activeTranslation = Color(0xFFAAD4FF),
    playGlyph = Color(0xFF0D1B36),
    favorite = Color(0xFFFF6B81),
)

private val SletiaNowPlayingColors = NowPlayingColors(
    scrimTop = Color(0xFF21153D).copy(alpha = 0.68f),
    scrimMid = Color(0xFF180F30).copy(alpha = 0.78f),
    scrimBottom = Color(0xFF100922).copy(alpha = 0.88f),
    base = Color(0xFF100922),
    glow = Color(0xFFB0A8F1).copy(alpha = 0.18f),
    activeAccent = Color(0xFFCBB8FF),
    activeTranslation = Color(0xFFD8C7FF),
    playGlyph = Color(0xFF1D1238),
    favorite = Color(0xFFFF5C7A),
)

private val InactiveControl = Color.White.copy(alpha = 0.72f)

private fun Modifier.dragToDismiss(
    onDragDelta: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onDragCancel: () -> Unit,
): Modifier = pointerInput(Unit) {
    val tracker = VelocityTracker()
    detectVerticalDragGestures(
        onDragStart = { tracker.resetTracking() },
        onVerticalDrag = { change, dragAmount ->
            tracker.addPosition(change.uptimeMillis, change.position)
            change.consume()
            onDragDelta(dragAmount)
        },
        onDragEnd = { onDragEnd(tracker.calculateVelocity().y) },
        onDragCancel = onDragCancel,
    )
}

/** 窗口内全屏正在播放页（Apple Music / iOS 风格弹性覆层，支持下拉跟手收起）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    state: PlaybackUiState,
    lyrics: LyricsUiState,
    lyricOffsetMs: Long,
    onAdjustLyricOffset: (Long) -> Unit,
    onResetLyricOffset: () -> Unit,
    isFavorite: Boolean,
    progress: () -> Float,
    containerHeightPx: Float,
    onDragDelta: (Float) -> Unit,
    onDragEnd: (Float) -> Unit,
    onDragCancel: () -> Unit,
    onDismiss: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeek: (Long) -> Unit,
    onNext: () -> Unit,
    onPrev: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onToggleFavorite: () -> Unit,
    onPlayQueueItem: (Int) -> Unit,
) {
    val track = state.currentTrack ?: return
    val palette = StarTheme.palette
    val npc = if (palette.skin == ThemeSkin.SLETIA) SletiaNowPlayingColors else DefaultNowPlayingColors
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }
    val blockThrough = remember { MutableInteractionSource() }
    val sheetShape = remember { RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp) }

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
        // 氛围背景：放大的封面 + Liquid Glass 模糊/折射（保留每首歌封面的色调）
        // 预模糊的 64×64 缓存图拉伸铺满：动画期间零 GPU 模糊、零背景“弹出”
        val backdropContext = LocalContext.current
        val coverUrl = track.coverUrl
        var backdrop by remember(coverUrl) { mutableStateOf(BlurredBackdropCache.peek(coverUrl)) }
        LaunchedEffect(coverUrl) {
            if (backdrop == null && !coverUrl.isNullOrBlank()) {
                backdrop = BlurredBackdropCache.get(backdropContext, coverUrl)
            }
        }
        val blurred = backdrop
        if (blurred != null) {
            Image(
                bitmap = blurred,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                filterQuality = FilterQuality.High,
                modifier = Modifier.fillMaxSize().scale(1.15f),
            )
        }
        // 深色高饱和渐变遮罩：即使封面很亮也不会过曝
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(listOf(npc.scrimTop, npc.scrimMid, npc.scrimBottom)),
            ),
        )
        // 顶部轻微环境光
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to npc.glow, 0.45f to Color.Transparent),
            ),
        )

        Column(
            Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            // 顶部拖拽手柄 + 标题栏：无论封面还是歌词模式，都支持向下拖动收起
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
                    Text(
                        if (showLyrics) "歌词" else "正在播放",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .then(if (showLyrics) Modifier.background(npc.activeAccent.copy(alpha = 0.22f)) else Modifier)
                            .clickable { showLyrics = !showLyrics },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Lyrics,
                            contentDescription = if (showLyrics) "显示封面" else "歌词",
                            tint = if (showLyrics) npc.activeAccent else Color.White,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // 封面模式支持直接下滑收起；歌词模式把纵向手势完全让给 LazyColumn 滚动
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .then(if (!showLyrics) Modifier.dragToDismiss(onDragDelta, onDragEnd, onDragCancel) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (showLyrics) {
                    LyricsPanel(
                        lyrics = lyrics,
                        positionMs = state.positionMs,
                        lyricOffsetMs = lyricOffsetMs,
                        hasLyrics = track.hasLyrics,
                        onSeek = onSeek,
                        onAdjustOffset = onAdjustLyricOffset,
                        onResetOffset = onResetLyricOffset,
                        activeTranslation = npc.activeTranslation,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    CoverArt(
                        track.coverUrl,
                        Modifier
                            .fillMaxWidth(0.92f)
                            .aspectRatio(1f)
                            .graphicsLayer {
                                // 纯 GPU 变换：随展开进度 0.88 → 1.0 放大，并轻微上移归位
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

            Spacer(Modifier.height(20.dp))

            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(track.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · "),
                        color = Color.White.copy(alpha = 0.74f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
                IconButton(onClick = onToggleFavorite) {
                    Icon(
                        if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isFavorite) "取消收藏" else "收藏",
                        tint = if (isFavorite) npc.favorite else Color.White.copy(alpha = 0.85f),
                        modifier = Modifier.size(28.dp),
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
                // 纯白圆 + 深色图标：在深色氛围背景上对比最强，杜绝白底白图标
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
            Spacer(Modifier.height(12.dp))
        }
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
    lyricOffsetMs: Long,
    hasLyrics: Boolean,
    onSeek: (Long) -> Unit,
    onAdjustOffset: (Long) -> Unit,
    onResetOffset: () -> Unit,
    activeTranslation: Color,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            lyrics.loading -> CircularProgressIndicator(color = Color.White)
            !hasLyrics || lyrics.lines.isEmpty() -> Text("这首歌暂无同步歌词", color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp)
            else -> {
                SyncedLyrics(
                    lines = lyrics.lines,
                    positionMs = positionMs,
                    lyricOffsetMs = lyricOffsetMs,
                    onSeek = onSeek,
                    translationColor = activeTranslation,
                )
                LyricOffsetBar(
                    offsetMs = lyricOffsetMs,
                    onAdjust = onAdjustOffset,
                    onReset = onResetOffset,
                    modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp),
                )
            }
        }
    }
}

@Composable
private fun LyricOffsetBar(
    offsetMs: Long,
    onAdjust: (Long) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = when {
        offsetMs > 0L -> "提前 +" + String.format("%.1fs", offsetMs / 1000.0)
        offsetMs < 0L -> "延后 " + String.format("%.1fs", offsetMs / 1000.0)
        else -> "歌词同步"
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.34f))
            .padding(horizontal = 6.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(
            "延后 -0.5s",
            color = Color.White.copy(alpha = 0.82f),
            fontSize = 11.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable { onAdjust(-500L) }
                .padding(horizontal = 10.dp, vertical = 5.dp),
        )
        Text(
            label,
            color = if (offsetMs != 0L) Color.White else Color.White.copy(alpha = 0.72f),
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .background(if (offsetMs != 0L) Color.White.copy(alpha = 0.16f) else Color.Transparent)
                .clickable(onClick = onReset)
                .padding(horizontal = 10.dp, vertical = 5.dp),
        )
        Text(
            "提前 +0.5s",
            color = Color.White.copy(alpha = 0.82f),
            fontSize = 11.sp,
            modifier = Modifier
                .clip(RoundedCornerShape(50))
                .clickable { onAdjust(500L) }
                .padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun SyncedLyrics(lines: List<LyricLine>, positionMs: Long, lyricOffsetMs: Long, onSeek: (Long) -> Unit, translationColor: Color) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    // +250ms 默认视觉提前量 + 按曲目保存的用户微调偏移（正值=提前，负值=延后）
    val current = LrcParser.currentIndex(lines, (positionMs + 250L + lyricOffsetMs).coerceAtLeast(0L))

    // 区分“用户手指手动拖动”与“animateScrollToItem 自身引起的滚动”，避免自锁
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

    // 打开歌词页时直接定位到当前演唱行；若处于前奏则标记已初始化，首句开唱时平滑滚入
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
                        .clickable {
                            resumeJob?.cancel()
                            isUserDragging = false
                            pauseAutoScroll = false
                            onSeek(line.timeMs)
                            scope.launch { listState.animateScrollToItem(index = index, scrollOffset = 0) }
                        }
                        .padding(vertical = 2.dp),
                ) {
                    if (line.text.isNotBlank()) {
                        Text(
                            line.text,
                            color = color,
                            fontSize = if (active) 25.sp else 20.sp,
                            fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                            lineHeight = if (active) 32.sp else 27.sp,
                        )
                    }
                    if (!line.translation.isNullOrBlank()) {
                        Text(
                            line.translation,
                            color = if (active) translationColor else Color.White.copy(alpha = 0.30f),
                            fontSize = if (active) 16.sp else 14.sp,
                            fontWeight = if (active) FontWeight.Medium else FontWeight.Normal,
                        )
                    }
                }
            }
        }
    }
}
