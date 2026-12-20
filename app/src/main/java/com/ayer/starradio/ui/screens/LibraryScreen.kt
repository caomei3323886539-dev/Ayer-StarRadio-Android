package com.ayer.starradio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayer.starradio.data.CatalogState
import com.ayer.starradio.data.Track
import com.ayer.starradio.playback.PlaybackUiState
import com.ayer.starradio.ui.components.TrackListItem
import com.ayer.starradio.ui.theme.StarTheme
import com.ayer.starradio.ui.theme.liquidGlass

enum class LibraryFilter(val label: String) { ALL("全部"), FAVORITES("收藏"), RECENT("最近播放") }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    catalog: CatalogState,
    playback: PlaybackUiState,
    favorites: Set<String>,
    recentIds: List<String>,
    contentPadding: PaddingValues,
    onPlay: (Track, List<Track>) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onRefresh: () -> Unit,
) {
    val palette = StarTheme.palette
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }

    val list = remember(catalog.tracks, favorites, recentIds, query, filter) {
        val byId = catalog.tracks.associateBy { it.id }
        val base = when (filter) {
            LibraryFilter.ALL -> catalog.tracks.distinctBy { it.id }
            LibraryFilter.FAVORITES -> catalog.tracks.filter { it.id in favorites }.distinctBy { it.id }
            LibraryFilter.RECENT -> recentIds.mapNotNull { byId[it] }.distinctBy { it.id }
        }
        val q = query.trim()
        if (q.isEmpty()) base else base.filter {
            it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true)
        }
    }

    PullToRefreshBox(
        isRefreshing = catalog.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = contentPadding.calculateTopPadding() + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 16.dp,
            ),
        ) {
            item {
                Text("资料库", color = palette.onBackground, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 20.dp))
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        Modifier
                            .weight(1f)
                            .liquidGlass(RoundedCornerShape(16.dp))
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.onBackgroundMuted, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f)) {
                            if (query.isEmpty()) Text("搜索歌曲、专辑", color = palette.onBackgroundMuted, fontSize = 15.sp)
                            BasicTextField(
                                value = query,
                                onValueChange = { query = it },
                                singleLine = true,
                                textStyle = TextStyle(color = palette.onBackground, fontSize = 15.sp),
                                cursorBrush = SolidColor(palette.accent),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (query.isNotEmpty()) {
                            Icon(Icons.Rounded.Clear, contentDescription = "清除", tint = palette.onBackgroundMuted,
                                modifier = Modifier.size(20.dp).clickable { query = "" })
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Box(
                        Modifier
                            .size(44.dp)
                            .liquidGlass(RoundedCornerShape(16.dp), strong = true)
                            .clickable(enabled = !catalog.isRefreshing, onClick = onRefresh),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (catalog.isRefreshing) CircularProgressIndicator(Modifier.size(20.dp), color = palette.accent, strokeWidth = 2.dp)
                        else Icon(Icons.Rounded.Refresh, contentDescription = "同步线上曲库", tint = palette.onBackground)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LibraryFilter.entries.forEach { f ->
                        val selected = f == filter
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .then(if (selected) Modifier.background(palette.accent) else Modifier.liquidGlass(RoundedCornerShape(50)))
                                .clickable { filter = f }
                                .padding(horizontal = 16.dp, vertical = 7.dp),
                        ) {
                            Text(
                                f.label,
                                color = if (selected) (if (palette.skin == com.ayer.starradio.data.ThemeSkin.SLETIA) androidx.compose.ui.graphics.Color(0xFF4C327F) else if (palette.isDark) androidx.compose.ui.graphics.Color(0xFF061326) else androidx.compose.ui.graphics.Color.White) else palette.onBackground,
                                fontSize = 14.sp,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
            }

            if (list.isEmpty()) {
                item {
                    Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                        Text(
                            when {
                                catalog.tracks.isEmpty() -> "曲库为空，下拉或点击刷新同步"
                                query.isNotBlank() -> "没有找到与「$query」相关的曲目"
                                filter == LibraryFilter.FAVORITES -> "还没有收藏的曲目"
                                filter == LibraryFilter.RECENT -> "还没有播放记录"
                                else -> "暂无曲目"
                            },
                            color = palette.onBackgroundMuted,
                        )
                    }
                }
            }

            items(list, key = { it.id }) { t ->
                TrackListItem(
                    track = t,
                    isCurrent = playback.currentTrack?.id == t.id,
                    isPlaying = playback.isPlaying,
                    isFavorite = t.id in favorites,
                    onClick = { onPlay(t, list) },
                    onToggleFavorite = { onToggleFavorite(t.id) },
                    modifier = Modifier.padding(horizontal = 12.dp),
                )
            }
        }
    }
}
