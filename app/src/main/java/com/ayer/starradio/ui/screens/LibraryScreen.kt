package com.ayer.starradio.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import com.ayer.starradio.ui.StarRadioViewModel
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayer.starradio.data.CatalogState
import com.ayer.starradio.data.LocalMusicScanner
import com.ayer.starradio.data.OfflineAudioCacheManager
import com.ayer.starradio.data.OfflineCacheState
import com.ayer.starradio.data.Track
import com.ayer.starradio.data.UserPlaylist
import com.ayer.starradio.playback.PlaybackUiState
import com.ayer.starradio.ui.components.CoverArt
import com.ayer.starradio.ui.components.PlaylistNameDialog
import com.ayer.starradio.ui.components.TrackListItem
import com.ayer.starradio.ui.theme.StarTheme
import com.ayer.starradio.ui.theme.liquidGlass

enum class LibraryFilter(val label: String) {
    ALL("全部"),
    FAVORITES("收藏"),
    PLAYLISTS("歌单"),
    LOCAL("本机音乐"),
    RECENT("最近播放"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    catalog: CatalogState,
    localTracks: List<Track>,
    localScanning: Boolean,
    playback: PlaybackUiState,
    favorites: Set<String>,
    recentIds: List<String>,
    playlists: List<UserPlaylist>,
    offlineCache: OfflineCacheState,
    contentPadding: PaddingValues,
    onPlay: (Track, List<Track>) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onAddToPlaylist: (Track) -> Unit,
    onToggleOfflineCache: (Track) -> Unit,
    onAddToQueue: (Track) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onRenamePlaylist: (String, String) -> Unit,
    onDeletePlaylist: (String, String) -> Unit,
    onRemoveFromPlaylist: (String, String) -> Unit,
    onScanLocalMusic: () -> Unit,
    onRefresh: () -> Unit,
    sortOrder: com.ayer.starradio.data.LibrarySortOrder = com.ayer.starradio.data.LibrarySortOrder.DEFAULT,
    onSelectSortOrder: (com.ayer.starradio.data.LibrarySortOrder) -> Unit = {},
    durations: Map<String, Long> = emptyMap(),
    newTrackIds: Set<String> = emptySet(),
    onDismissNewTracks: () -> Unit = {},
    playlistCacheProgress: StarRadioViewModel.PlaylistCacheProgress? = null,
    onCachePlaylistOffline: (String, List<Track>) -> Unit = { _, _ -> },
    onCancelPlaylistCache: () -> Unit = {},
) {
    val palette = StarTheme.palette
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(LibraryFilter.ALL) }
    var selectedPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    var showCreatePlaylist by remember { mutableStateOf(false) }
    var renamingPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var deletingPlaylist by remember { mutableStateOf<UserPlaylist?>(null) }
    var hasAudioPerm by remember { mutableStateOf(LocalMusicScanner.hasPermission(context)) }
    var showOnlyNew by rememberSaveable { mutableStateOf(false) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasAudioPerm = granted || LocalMusicScanner.hasPermission(context)
        if (hasAudioPerm) onScanLocalMusic()
    }

    val allById = remember(catalog.tracks, localTracks) { (catalog.tracks + localTracks).associateBy { it.id } }
    val activePlaylist = remember(playlists, selectedPlaylistId) {
        playlists.firstOrNull { it.id == selectedPlaylistId }
    }

    val unsortedTracks = remember(catalog.tracks, localTracks, favorites, recentIds, query, filter, allById) {
        val base = when (filter) {
            LibraryFilter.ALL -> catalog.tracks.distinctBy { it.id }
            LibraryFilter.FAVORITES -> (catalog.tracks + localTracks).filter { it.id in favorites }.distinctBy { it.id }
            LibraryFilter.RECENT -> recentIds.mapNotNull { allById[it] }.distinctBy { it.id }
            LibraryFilter.LOCAL -> localTracks
            LibraryFilter.PLAYLISTS -> emptyList()
        }
        val q = query.trim()
        if (q.isEmpty()) base else base.filter {
            it.title.contains(q, true) || it.artist.contains(q, true) || it.album.contains(q, true)
        }
    }

    val filteredTracks = remember(unsortedTracks, sortOrder, durations, showOnlyNew, newTrackIds) {
        val base = if (showOnlyNew && newTrackIds.isNotEmpty()) unsortedTracks.filter { it.id in newTrackIds } else unsortedTracks
        com.ayer.starradio.data.LibrarySorter.sort(base, sortOrder) { t -> t.durationMs ?: durations[t.id] ?: 0L }
    }
    LaunchedEffect(newTrackIds.isEmpty()) {
        if (newTrackIds.isEmpty()) showOnlyNew = false
    }

    PullToRefreshBox(
        isRefreshing = catalog.isRefreshing,
        onRefresh = onRefresh,
        modifier = Modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = listState,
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
                    Text("资料库", color = palette.onBackground, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    IconButton(onClick = onRefresh) {
                        if (catalog.isRefreshing) {
                            CircularProgressIndicator(Modifier.size(20.dp), color = palette.accent, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "同步曲库", tint = palette.onBackground)
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                if (newTrackIds.isNotEmpty()) {
                    com.ayer.starradio.ui.components.NewTracksNoticePill(
                        count = newTrackIds.size,
                        onClick = {
                            filter = LibraryFilter.ALL
                            selectedPlaylistId = null
                            query = ""
                            showOnlyNew = true
                            onDismissNewTracks()
                        },
                        modifier = Modifier.padding(horizontal = 0.dp),
                    )
                }
                if (showOnlyNew) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("正在查看新上架歌曲", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        Text(
                            "显示全部",
                            color = palette.onBackgroundMuted,
                            fontSize = 13.sp,
                            modifier = Modifier.clip(RoundedCornerShape(50)).clickable { showOnlyNew = false }.padding(horizontal = 8.dp, vertical = 4.dp),
                        )
                    }
                }

                // 搜索框
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .liquidGlass(RoundedCornerShape(16.dp))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Search, contentDescription = null, tint = palette.onBackgroundMuted, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text("搜索歌曲、专辑、艺术家", color = palette.onBackgroundMuted, fontSize = 15.sp)
                        }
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
                        Icon(
                            Icons.Rounded.Clear,
                            contentDescription = "清除",
                            tint = palette.onBackgroundMuted,
                            modifier = Modifier.size(18.dp).clickable { query = "" },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))

                // 分类页签（横向滚动，适配各类手机宽度）
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    LibraryFilter.entries.forEach { f ->
                        val selected = f == filter
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .then(
                                    if (selected) Modifier.background(palette.accent)
                                    else Modifier.liquidGlass(RoundedCornerShape(50)),
                                )
                                .clickable {
                                    filter = f
                                    if (f != LibraryFilter.PLAYLISTS) selectedPlaylistId = null
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                        ) {
                            Text(
                                f.label,
                                color = if (selected) Color.White else palette.onBackground,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                // 排序方式：默认 / 歌名 A–Z / 歌手 / 时长
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("排序", color = palette.onBackgroundMuted, fontSize = 12.sp)
                    com.ayer.starradio.data.LibrarySortOrder.entries.forEach { o ->
                        val selected = o == sortOrder
                        Box(
                            Modifier
                                .clip(RoundedCornerShape(50))
                                .then(if (selected) Modifier.background(palette.accent.copy(alpha = 0.18f)) else Modifier)
                                .clickable { onSelectSortOrder(o) }
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text(
                                o.label,
                                color = if (selected) palette.accent else palette.onBackgroundMuted,
                                fontSize = 12.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            when (filter) {
                LibraryFilter.PLAYLISTS -> {
                    if (activePlaylist != null) {
                        val plTracks = activePlaylist.trackIds.mapNotNull { allById[it] }
                        item {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .liquidGlass(RoundedCornerShape(20.dp))
                                    .padding(14.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(onClick = { selectedPlaylistId = null }) {
                                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "返回歌单列表", tint = palette.onBackground)
                                    }
                                    Column(Modifier.weight(1f)) {
                                        Text(activePlaylist.name, color = palette.onBackground, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${plTracks.size} 首歌曲", color = palette.onBackgroundMuted, fontSize = 12.sp)
                                    }
                                    IconButton(onClick = { renamingPlaylist = activePlaylist }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "重命名歌单", tint = palette.onBackgroundMuted)
                                    }
                                    IconButton(onClick = { deletingPlaylist = activePlaylist }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除歌单", tint = palette.onBackgroundMuted)
                                    }
                                }
                                if (plTracks.isNotEmpty()) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .background(palette.accent)
                                            .clickable { onPlay(plTracks.first(), plTracks) }
                                            .padding(horizontal = 16.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("播放全部", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    val caching = playlistCacheProgress?.takeIf { it.playlistId == activePlaylist.id }
                                    Row(
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(50))
                                            .liquidGlass(RoundedCornerShape(50))
                                            .clickable {
                                                if (caching != null) onCancelPlaylistCache()
                                                else onCachePlaylistOffline(activePlaylist.id, plTracks)
                                            }
                                            .padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        if (caching != null) {
                                            CircularProgressIndicator(Modifier.size(14.dp), color = palette.accent, strokeWidth = 2.dp)
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                "正在缓存 " + (caching.done + 1).coerceAtMost(caching.total) + " / " + caching.total + " · 取消",
                                                color = palette.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                                            )
                                        } else {
                                            Icon(Icons.Rounded.DownloadForOffline, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("离线缓存全部", color = palette.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        if (plTracks.isEmpty()) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                                    Text("歌单里还没有歌曲，可在任意歌曲菜单点击「加入歌单」", color = palette.onBackgroundMuted, fontSize = 14.sp)
                                }
                            }
                        } else {
                            items(plTracks, key = { activePlaylist.id + "_" + it.id }) { t ->
                                val key = OfflineAudioCacheManager.safeTrackKey(t.id)
                                TrackListItem(
                                    track = t,
                                    isCurrent = playback.currentTrack?.id == t.id,
                                    isPlaying = playback.isPlaying,
                                    isFavorite = t.id in favorites,
                                    isOfflineCached = key in offlineCache.cachedIds,
                                    isDownloading = key in offlineCache.downloadingIds,
                                    onClick = { onPlay(t, plTracks) },
                                    onToggleFavorite = { onToggleFavorite(t.id) },
                                    onToggleOfflineCache = { onToggleOfflineCache(t) },
                                    onAddToQueue = { onAddToQueue(t) },
                                    onRemoveFromPlaylist = { onRemoveFromPlaylist(activePlaylist.id, t.id) },
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                            }
                        }
                    } else {
                        item {
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(palette.accent.copy(alpha = 0.14f))
                                    .clickable { showCreatePlaylist = true }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Add, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("新建自定义歌单", color = palette.accent, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            }
                            Spacer(Modifier.height(10.dp))
                        }
                        val shownPlaylists = if (query.isBlank()) playlists else playlists.filter { it.name.contains(query.trim(), true) }
                        if (shownPlaylists.isEmpty()) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                                    Text("还没有自定义歌单，点击上方新建或从设置导入 JSON 备份", color = palette.onBackgroundMuted, fontSize = 14.sp)
                                }
                            }
                        } else {
                            items(shownPlaylists, key = { it.id }) { pl ->
                                val plTracks = pl.trackIds.mapNotNull { allById[it] }
                                val cover = plTracks.firstOrNull { !it.coverUrl.isNullOrBlank() }?.coverUrl
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 5.dp)
                                        .liquidGlass(RoundedCornerShape(18.dp))
                                        .clickable { selectedPlaylistId = pl.id }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    if (cover != null) {
                                        CoverArt(cover, Modifier.size(54.dp), corner = 12.dp)
                                    } else {
                                        Box(
                                            Modifier
                                                .size(54.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(palette.accent.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(Icons.AutoMirrored.Rounded.QueueMusic, contentDescription = null, tint = palette.accent, modifier = Modifier.size(26.dp))
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(pl.name, color = palette.onBackground, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${plTracks.size} 首歌曲", color = palette.onBackgroundMuted, fontSize = 13.sp)
                                    }
                                    if (plTracks.isNotEmpty()) {
                                        IconButton(onClick = { onPlay(plTracks.first(), plTracks) }) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "播放歌单", tint = palette.accent)
                                        }
                                    }
                                    IconButton(onClick = { renamingPlaylist = pl }) {
                                        Icon(Icons.Rounded.Edit, contentDescription = "重命名", tint = palette.onBackgroundMuted, modifier = Modifier.size(20.dp))
                                    }
                                    IconButton(onClick = { deletingPlaylist = pl }) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "删除", tint = palette.onBackgroundMuted, modifier = Modifier.size(20.dp))
                                    }
                                }
                            }
                        }
                    }
                }

                LibraryFilter.LOCAL -> {
                    if (!hasAudioPerm) {
                        item {
                            Column(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                                    .liquidGlass(RoundedCornerShape(22.dp))
                                    .padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Icon(Icons.Rounded.FolderOpen, contentDescription = null, tint = palette.accent, modifier = Modifier.size(42.dp))
                                Spacer(Modifier.height(10.dp))
                                Text("扫描手机本地音乐", color = palette.onBackground, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "授权读取音频权限后，可扫描本机 MP3 / FLAC / WAV / M4A / OGG 歌曲，直接播放、加入播放队列或收藏。",
                                    color = palette.onBackgroundMuted,
                                    fontSize = 13.sp,
                                )
                                Spacer(Modifier.height(16.dp))
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(palette.accent)
                                        .clickable { permLauncher.launch(LocalMusicScanner.requiredPermission()) }
                                        .padding(horizontal = 22.dp, vertical = 11.dp),
                                ) {
                                    Text("授权并扫描本机音乐", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    } else {
                        item {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("已扫描 ${localTracks.size} 首本机音频", color = palette.onBackgroundMuted, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(50))
                                        .background(palette.accent.copy(alpha = 0.14f))
                                        .clickable(enabled = !localScanning, onClick = onScanLocalMusic)
                                        .padding(horizontal = 14.dp, vertical = 7.dp),
                                ) {
                                    Text(if (localScanning) "扫描中…" else "重新扫描", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                        if (localScanning && filteredTracks.isEmpty()) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = palette.accent)
                                }
                            }
                        } else if (filteredTracks.isEmpty()) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                                    Text("未扫描到符合条件的本机音频（≥ 5 秒）", color = palette.onBackgroundMuted, fontSize = 14.sp)
                                }
                            }
                        } else {
                            items(filteredTracks, key = { it.id }) { t ->
                                TrackListItem(
                                    track = t,
                                    isCurrent = playback.currentTrack?.id == t.id,
                                    isPlaying = playback.isPlaying,
                                    isFavorite = t.id in favorites,
                                    onClick = { onPlay(t, filteredTracks) },
                                    onToggleFavorite = { onToggleFavorite(t.id) },
                                    onAddToPlaylist = { onAddToPlaylist(t) },
                                    onAddToQueue = { onAddToQueue(t) },
                                    modifier = Modifier.padding(horizontal = 12.dp),
                                )
                            }
                        }
                    }
                }

                else -> {
                    if (filteredTracks.isEmpty()) {
                        item {
                            Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                                Text(
                                    when (filter) {
                                        LibraryFilter.FAVORITES -> "还没有收藏的歌曲"
                                        LibraryFilter.RECENT -> "暂无播放记录"
                                        else -> if (query.isNotBlank()) "没有匹配的曲目" else "曲库为空，下拉刷新重试"
                                    },
                                    color = palette.onBackgroundMuted,
                                    fontSize = 15.sp,
                                )
                            }
                        }
                    } else {
                        items(filteredTracks, key = { it.id }) { t ->
                            val key = OfflineAudioCacheManager.safeTrackKey(t.id)
                            TrackListItem(
                                track = t,
                                isCurrent = playback.currentTrack?.id == t.id,
                                isPlaying = playback.isPlaying,
                                isFavorite = t.id in favorites,
                                isOfflineCached = key in offlineCache.cachedIds,
                                isDownloading = key in offlineCache.downloadingIds,
                                onClick = { onPlay(t, filteredTracks) },
                                onToggleFavorite = { onToggleFavorite(t.id) },
                                onAddToPlaylist = { onAddToPlaylist(t) },
                                onToggleOfflineCache = { onToggleOfflineCache(t) },
                                onAddToQueue = { onAddToQueue(t) },
                                modifier = Modifier.padding(horizontal = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCreatePlaylist) {
        PlaylistNameDialog(
            title = "新建自定义歌单",
            confirmLabel = "创建",
            onDismiss = { showCreatePlaylist = false },
            onConfirm = onCreatePlaylist,
        )
    }

    renamingPlaylist?.let { pl ->
        PlaylistNameDialog(
            title = "重命名歌单",
            initialName = pl.name,
            confirmLabel = "保存",
            onDismiss = { renamingPlaylist = null },
            onConfirm = { newName -> onRenamePlaylist(pl.id, newName) },
        )
    }

    deletingPlaylist?.let { pl ->
        AlertDialog(
            onDismissRequest = { deletingPlaylist = null },
            title = { Text("删除歌单", fontWeight = FontWeight.Bold) },
            text = { Text("确认删除「${pl.name}」吗？歌单内的歌曲本身不会被删除。") },
            confirmButton = {
                TextButton(onClick = {
                    if (selectedPlaylistId == pl.id) selectedPlaylistId = null
                    onDeletePlaylist(pl.id, pl.name)
                    deletingPlaylist = null
                }) { Text("删除", color = Color(0xFFE04556), fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { deletingPlaylist = null }) { Text("取消") }
            },
        )
    }
}
