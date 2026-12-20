package com.ayer.starradio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ayer.starradio.data.CatalogState
import com.ayer.starradio.data.OfflineAudioCacheManager
import com.ayer.starradio.data.OfflineCacheState
import com.ayer.starradio.data.Track
import com.ayer.starradio.playback.PlaybackUiState
import com.ayer.starradio.ui.components.CoverArt
import com.ayer.starradio.ui.components.RecentTrackCard
import com.ayer.starradio.ui.components.TrackListItem
import com.ayer.starradio.ui.theme.StarTheme
import com.ayer.starradio.ui.theme.liquidGlass

@Composable
fun HomeScreen(
    catalog: CatalogState,
    localTracks: List<Track>,
    playback: PlaybackUiState,
    favorites: Set<String>,
    recentIds: List<String>,
    offlineCache: OfflineCacheState,
    contentPadding: PaddingValues,
    onPlay: (Track, List<Track>) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onToggleOfflineCache: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onShuffleAll: () -> Unit,
    newTrackIds: Set<String> = emptySet(),
    onOpenNewTracks: () -> Unit = {},
) {
    val palette = StarTheme.palette
    val tracks = catalog.tracks
    val byId = remember(tracks, localTracks) { (tracks + localTracks).associateBy { it.id } }
    val recent = remember(recentIds, byId) { recentIds.mapNotNull { byId[it] }.distinctBy { it.id } }
    val hero = remember(tracks) { tracks.maxByOrNull { it.publishedAt.orEmpty() } ?: tracks.firstOrNull() }
    val deduped = remember(tracks) { tracks.distinctBy { it.id } }

    if (tracks.isEmpty()) {
        EmptyCatalog(catalog, contentPadding)
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
        ),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("立即收听", color = palette.onBackground, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (catalog.fromCache) "星音电台 · 离线缓存" else "星音电台 · 已同步线上曲库",
                        color = palette.onBackgroundMuted, fontSize = 13.sp,
                    )
                }
                Box(
                    Modifier
                        .liquidGlass(CircleShape, strong = true)
                        .clickable(onClick = onShuffleAll)
                        .padding(10.dp),
                ) {
                    Icon(Icons.Rounded.Shuffle, contentDescription = "随机播放全部", tint = palette.onBackground)
                }
            }
            Spacer(Modifier.height(16.dp))
        }

        if (newTrackIds.isNotEmpty()) {
            item {
                com.ayer.starradio.ui.components.NewTracksNoticePill(count = newTrackIds.size, onClick = onOpenNewTracks)
                Spacer(Modifier.height(8.dp))
            }
        }

        if (hero != null) {
            item {
                HeroCard(track = hero, onPlay = { onPlay(hero, deduped) })
                Spacer(Modifier.height(24.dp))
            }
        }

        if (recent.isNotEmpty()) {
            item {
                SectionTitle("最近播放")
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(recent, key = { it.id }) { t ->
                        RecentTrackCard(track = t, onClick = { onPlay(t, recent) })
                    }
                }
                Spacer(Modifier.height(20.dp))
            }
        }

        item { SectionTitle("全部曲目 · ${deduped.size}") }
        items(deduped, key = { it.id }) { t ->
            val key = OfflineAudioCacheManager.safeTrackKey(t.id)
            TrackListItem(
                track = t,
                isCurrent = playback.currentTrack?.id == t.id,
                isPlaying = playback.isPlaying,
                isFavorite = t.id in favorites,
                isOfflineCached = key in offlineCache.cachedIds,
                isDownloading = key in offlineCache.downloadingIds,
                onClick = { onPlay(t, deduped) },
                onToggleFavorite = { onToggleFavorite(t.id) },
                onAddToPlaylist = { onAddToPlaylist(t) },
                onToggleOfflineCache = { onToggleOfflineCache(t) },
                onAddToQueue = { onAddToQueue(t) },
                modifier = Modifier.padding(horizontal = 12.dp),
            )
        }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text,
        color = StarTheme.palette.onBackground,
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
    )
}

@Composable
private fun HeroCard(track: Track, onPlay: () -> Unit) {
    val palette = StarTheme.palette
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .aspectRatio(1f)
            .clip(RoundedCornerShape(28.dp))
            .clickable(onClick = onPlay),
    ) {
        if (!track.coverUrl.isNullOrBlank()) {
            AsyncImage(model = track.coverUrl, contentDescription = track.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            CoverArt(null, Modifier.fillMaxSize(), corner = 28.dp)
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0.45f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f)),
            ),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(20.dp).fillMaxWidth(0.78f)) {
            Text("精选推荐", color = palette.accentSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Text(track.title, color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(track.album.ifBlank { track.artist }, color = Color.White.copy(alpha = 0.8f), fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
                .size(52.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.94f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = "播放", tint = Color(0xFF0D1B36), modifier = Modifier.size(32.dp))
        }
    }
}

@Composable
fun EmptyCatalog(catalog: CatalogState, contentPadding: PaddingValues) {
    val palette = StarTheme.palette
    Box(
        Modifier.fillMaxSize().padding(contentPadding).padding(32.dp),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (catalog.isRefreshing) {
                CircularProgressIndicator(color = palette.accent)
                Spacer(Modifier.height(16.dp))
                Text("正在同步星音电台曲库…", color = palette.onBackground)
            } else {
                Text("暂时没有可显示的曲目", color = palette.onBackground, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                catalog.error?.let {
                    Spacer(Modifier.height(8.dp))
                    Text("同步失败：$it", color = palette.onBackgroundMuted, fontSize = 13.sp)
                }
                Spacer(Modifier.height(8.dp))
                Text("可在「资料库」或「设置」中手动刷新", color = palette.onBackgroundMuted, fontSize = 13.sp)
            }
        }
    }
}
