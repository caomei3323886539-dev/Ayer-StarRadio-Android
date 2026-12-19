package com.ayer.starradio.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.ayer.starradio.data.LrcParser
import com.ayer.starradio.data.LyricLine
import com.ayer.starradio.playback.PlaybackUiState
import com.ayer.starradio.playback.RepeatMode
import com.ayer.starradio.ui.LyricsUiState
import com.ayer.starradio.ui.theme.StarTheme
import com.ayer.starradio.ui.theme.liquidGlass
import com.ayer.starradio.ui.theme.liquidGlassBackdrop

/** 全屏正在播放页（模态）。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    state: PlaybackUiState,
    lyrics: LyricsUiState,
    isFavorite: Boolean,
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
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    var showQueue by rememberSaveable { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Box(Modifier.fillMaxSize().background(palette.backgroundBottom)) {
            // 氛围背景：放大的封面 + Liquid Glass 模糊/折射
            if (!track.coverUrl.isNullOrBlank()) {
                AsyncImage(
                    model = track.coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .scale(1.4f)
                        .liquidGlassBackdrop(radius = 60.dp),
                )
            } else {
                Box(Modifier.fillMaxSize().background(palette.backgroundBrush))
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        listOf(
                            palette.backgroundTop.copy(alpha = 0.55f),
                            palette.backgroundMid.copy(alpha = 0.7f),
                            palette.backgroundBottom.copy(alpha = 0.92f),
                        ),
                    ),
                ),
            )

            Column(
                Modifier
                    .fillMaxSize()
                    .systemBarsPadding()
                    .padding(horizontal = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "收起", tint = Color.White, modifier = Modifier.size(32.dp))
                    }
                    Text(
                        "正在播放",
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 13.sp,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { showLyrics = !showLyrics }) {
                        Icon(
                            Icons.Rounded.Lyrics,
                            contentDescription = "歌词",
                            tint = if (showLyrics) palette.accent else Color.White,
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (showLyrics) {
                        LyricsPanel(
                            lyrics = lyrics,
                            positionMs = state.positionMs,
                            hasLyrics = track.hasLyrics,
                            onSeek = onSeek,
                            modifier = Modifier.fillMaxSize(),
                        )
                    } else {
                        CoverArt(
                            track.coverUrl,
                            Modifier
                                .fillMaxWidth(0.92f)
                                .aspectRatio(1f)
                                .shadow(28.dp, RoundedCornerShape(28.dp)),
                            corner = 28.dp,
                        )
                    }
                }

                Spacer(Modifier.height(20.dp))

                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(track.title, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOf(track.artist, track.album).filter { it.isNotBlank() }.joinToString(" · "),
                            color = Color.White.copy(alpha = 0.72f), fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    IconButton(onClick = onToggleFavorite) {
                        Icon(
                            if (isFavorite) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isFavorite) "取消收藏" else "收藏",
                            tint = if (isFavorite) palette.highlight else Color.White,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                SeekBar(state = state, onSeek = onSeek)
                Spacer(Modifier.height(6.dp))

                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onToggleShuffle) {
                        Icon(Icons.Rounded.Shuffle, contentDescription = "随机播放", tint = if (state.shuffleEnabled) palette.accent else Color.White.copy(alpha = 0.7f))
                    }
                    IconButton(onClick = onPrev) {
                        Icon(Icons.Rounded.SkipPrevious, contentDescription = "上一首", tint = Color.White, modifier = Modifier.size(40.dp))
                    }
                    Box(
                        Modifier
                            .size(76.dp)
                            .liquidGlass(CircleShape, strong = true)
                            .clickable(onClick = onTogglePlayPause),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (state.buffering) {
                            CircularProgressIndicator(Modifier.size(34.dp), color = Color.White, strokeWidth = 3.dp)
                        } else {
                            val showPause = state.playWhenReady
                            Icon(
                                if (showPause) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = if (showPause) "暂停" else "播放",
                                tint = Color.White,
                                modifier = Modifier.size(44.dp),
                            )
                        }
                    }
                    IconButton(onClick = onNext) {
                        Icon(Icons.Rounded.SkipNext, contentDescription = "下一首", tint = Color.White, modifier = Modifier.size(40.dp))
                    }
                    IconButton(onClick = onCycleRepeat) {
                        Icon(
                            if (state.repeatMode == RepeatMode.ONE) Icons.Rounded.RepeatOne else Icons.Rounded.Repeat,
                            contentDescription = when (state.repeatMode) { RepeatMode.OFF -> "循环：关闭"; RepeatMode.ALL -> "循环：全部"; RepeatMode.ONE -> "循环：单曲" },
                            tint = if (state.repeatMode != RepeatMode.OFF) palette.accent else Color.White.copy(alpha = 0.7f),
                        )
                    }
                }

                Spacer(Modifier.height(8.dp))
                Text(
                    "播放队列 · ${state.queue.size} 首",
                    color = Color.White.copy(alpha = 0.75f),
                    fontSize = 13.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { showQueue = true }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                )
                Spacer(Modifier.height(12.dp))
            }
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SeekBar(state: PlaybackUiState, onSeek: (Long) -> Unit) {
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val value = if (dragging) dragValue else state.progress
    Column(Modifier.fillMaxWidth()) {
        Slider(
            value = value.coerceIn(0f, 1f),
            onValueChange = { dragging = true; dragValue = it },
            onValueChangeFinished = {
                if (state.durationMs > 0) onSeek((dragValue * state.durationMs).toLong())
                dragging = false
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color.White.copy(alpha = 0.25f),
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            val pos = if (dragging && state.durationMs > 0) (dragValue * state.durationMs).toLong() else state.positionMs
            Text(formatTime(pos), color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
            Text(if (state.durationMs > 0) formatTime(state.durationMs) else "--:--", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
        }
    }
}

@Composable
fun LyricsPanel(
    lyrics: LyricsUiState,
    positionMs: Long,
    hasLyrics: Boolean,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = StarTheme.palette
    Box(modifier.liquidGlass(RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
        when {
            lyrics.loading -> CircularProgressIndicator(color = Color.White)
            !hasLyrics || lyrics.lines.isEmpty() -> Text("这首歌暂无同步歌词", color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp)
            else -> SyncedLyrics(lines = lyrics.lines, positionMs = positionMs, onSeek = onSeek, accent = palette.accent)
        }
    }
}

@Composable
private fun SyncedLyrics(lines: List<LyricLine>, positionMs: Long, onSeek: (Long) -> Unit, accent: Color) {
    val listState = rememberLazyListState()
    val current = LrcParser.currentIndex(lines, positionMs)
    LaunchedEffect(current) {
        if (current >= 0) {
            val info = listState.layoutInfo
            val item = info.visibleItemsInfo.firstOrNull { it.index == current }
            val viewportCenter = (info.viewportStartOffset + info.viewportEndOffset) / 2
            if (item != null) {
                listState.animateScrollBy((item.offset + item.size / 2 - viewportCenter).toFloat())
            } else {
                listState.animateScrollToItem(current)
            }
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(vertical = 160.dp, horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        itemsIndexed(lines) { index, line ->
            val active = index == current
            val color by animateColorAsState(if (active) Color.White else Color.White.copy(alpha = 0.45f), label = "lyricColor")
            Column(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { onSeek(line.timeMs) },
            ) {
                if (line.text.isNotBlank()) {
                    Text(
                        line.text,
                        color = color,
                        fontSize = if (active) 23.sp else 19.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.SemiBold,
                    )
                }
                if (!line.translation.isNullOrBlank()) {
                    Text(
                        line.translation,
                        color = if (active) accent else Color.White.copy(alpha = 0.35f),
                        fontSize = if (active) 16.sp else 14.sp,
                    )
                }
            }
        }
    }
}
