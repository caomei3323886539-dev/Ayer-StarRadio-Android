package com.ayer.starradio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ayer.starradio.data.OfflineAudioCacheManager
import com.ayer.starradio.data.Track
import com.ayer.starradio.ui.components.AddToPlaylistSheet
import com.ayer.starradio.ui.components.BlurredBackdropCache
import com.ayer.starradio.ui.components.MiniPlayerBar
import com.ayer.starradio.ui.components.NowPlayingSheet
import com.ayer.starradio.ui.components.SplashOverlay
import com.ayer.starradio.ui.screens.HomeScreen
import com.ayer.starradio.ui.screens.LibraryScreen
import com.ayer.starradio.ui.screens.SettingsScreen
import com.ayer.starradio.ui.theme.StarTheme
import com.ayer.starradio.ui.theme.StarRadioTheme
import com.ayer.starradio.ui.theme.liquidGlass
import kotlinx.coroutines.launch

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    HOME("home", "立即收听", Icons.Rounded.Home),
    LIBRARY("library", "资料库", Icons.Rounded.LibraryMusic),
    SETTINGS("settings", "设置", Icons.Rounded.Settings),
}

@Composable
fun StarRadioRoot(vm: StarRadioViewModel = viewModel()) {
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val showSplash by vm.showSplash.collectAsStateWithLifecycle()
    val prefsLoaded by vm.prefsLoaded.collectAsStateWithLifecycle()
    var isNowPlayingOpen by rememberSaveable { mutableStateOf(false) }
    val nowPlayingProgress = remember { Animatable(if (isNowPlayingOpen) 1f else 0f) }
    val darkSystemBars by remember { derivedStateOf { nowPlayingProgress.value > 0.5f } }

    StarRadioTheme(
        skin = prefs.themeSkin,
        forceDarkSystemBars = darkSystemBars || showSplash,
    ) {
        Box(Modifier.fillMaxSize()) {
            StarRadioScaffold(
                vm = vm,
                isNowPlayingOpen = isNowPlayingOpen,
                onNowPlayingOpenChange = { isNowPlayingOpen = it },
                nowPlayingProgress = nowPlayingProgress,
            )
            if (showSplash) {
                SplashOverlay(
                    themeSkin = prefs.themeSkin,
                    prefsLoaded = prefsLoaded,
                    onFinished = vm::markSplashFinished,
                )
            }
        }
    }
}

@Composable
private fun StarRadioScaffold(
    vm: StarRadioViewModel,
    isNowPlayingOpen: Boolean,
    onNowPlayingOpenChange: (Boolean) -> Unit,
    nowPlayingProgress: Animatable<Float, *>,
) {
    val palette = StarTheme.palette
    val prefs by vm.prefs.collectAsStateWithLifecycle()
    val catalog by vm.catalog.collectAsStateWithLifecycle()
    val localTracks by vm.localTracks.collectAsStateWithLifecycle()
    val localScanning by vm.localScanning.collectAsStateWithLifecycle()
    val playback by vm.playback.collectAsStateWithLifecycle()
    val offlineCache by vm.offlineCache.collectAsStateWithLifecycle()
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val sleepTimer by vm.sleepTimer.collectAsStateWithLifecycle()
    val sleepNow by vm.sleepNowMs.collectAsStateWithLifecycle()
    val updateDialog by vm.updateDialog.collectAsStateWithLifecycle()
    val updateChecking by vm.updateChecking.collectAsStateWithLifecycle()
    val updateDownloading by vm.updateDownloading.collectAsStateWithLifecycle()
    val updateDownloadProgress by vm.updateDownloadProgress.collectAsStateWithLifecycle()
    val durations by vm.durations.collectAsStateWithLifecycle()
    val playlistCacheProgress by vm.playlistCacheProgress.collectAsStateWithLifecycle()

    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: Tab.HOME.route
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    var playlistTargetTrack by remember { mutableStateOf<Track?>(null) }

    LaunchedEffect(playback.currentTrack?.id, playback.durationMs) {
        vm.noteDuration(playback.currentTrack?.id, playback.durationMs)
    }
    LaunchedEffect(prefs.librarySortOrder) {
        if (prefs.librarySortOrder == com.ayer.starradio.data.LibrarySortOrder.DURATION) {
            vm.setLibrarySortOrder(com.ayer.starradio.data.LibrarySortOrder.DURATION)
        }
    }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.consumeMessage() }
    }
    LaunchedEffect(playback.error) {
        playback.error?.let { snackbar.showSnackbar(it); vm.player.clearError() }
    }

    // 切歌时提前在后台预热 64×64 模糊背景与封面取色，点开播放页瞬间即可零延迟呈现
    val preloadContext = LocalContext.current
    val currentCoverUrl = playback.currentTrack?.coverUrl
    LaunchedEffect(currentCoverUrl) {
        if (!currentCoverUrl.isNullOrBlank()) {
            BlurredBackdropCache.getBackdrop(preloadContext, currentCoverUrl)
        }
    }

    val openNowPlaying: () -> Unit = {
        onNowPlayingOpenChange(true)
        scope.launch {
            nowPlayingProgress.animateTo(
                1f,
                spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow),
            )
        }
    }
    val closeNowPlaying: () -> Unit = {
        scope.launch {
            nowPlayingProgress.animateTo(
                0f,
                tween(durationMillis = 240, easing = FastOutSlowInEasing),
            )
            onNowPlayingOpenChange(false)
        }
    }

    val showNowPlayingSheet by remember {
        derivedStateOf { playback.hasTrack && (isNowPlayingOpen || nowPlayingProgress.value > 0.002f) }
    }

    BackHandler(enabled = isNowPlayingOpen) { closeNowPlaying() }

    val bottomSpace = if (playback.hasTrack) 168.dp else 94.dp

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(palette.backgroundTop, palette.backgroundMid, palette.backgroundBottom)),
            ),
    ) {
        val containerHeightPx = with(density) { maxHeight.toPx().coerceAtLeast(1f) }

        // 背景主体（随播放页展开轻柔缩入 0.94 + 暗化，纯 GPU graphicsLayer 变换）
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = nowPlayingProgress.value
                    val s = 1f - 0.06f * p
                    scaleX = s
                    scaleY = s
                },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            0f to palette.accent.copy(alpha = 0.14f),
                            0.75f to Color.Transparent,
                        ),
                    ),
            )

            Box(Modifier.fillMaxSize().statusBarsPadding()) {
                NavHost(navController = nav, startDestination = Tab.HOME.route) {
                    composable(Tab.HOME.route) {
                        HomeScreen(
                            catalog = catalog,
                            localTracks = localTracks,
                            playback = playback,
                            favorites = prefs.favoriteIds,
                            recentIds = prefs.history.map { it.trackId },
                            offlineCache = offlineCache,
                            contentPadding = PaddingValues(bottom = bottomSpace),
                            onPlay = vm::play,
                            onToggleFavorite = vm::toggleFavorite,
                            onAddToPlaylist = { playlistTargetTrack = it },
                            onToggleOfflineCache = vm::toggleOfflineCache,
                            onAddToQueue = vm::enqueue,
                            newTrackIds = prefs.pendingNewTrackIds,
                            onOpenNewTracks = {
                                vm.dismissNewTracksNotice()
                                nav.navigate(Tab.LIBRARY.route) {
                                    popUpTo(Tab.HOME.route) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            },
                            onShuffleAll = {
                                val tracks = catalog.tracks.shuffled()
                                if (tracks.isNotEmpty()) vm.play(tracks.first(), tracks)
                            },
                        )
                    }
                    composable(Tab.LIBRARY.route) {
                        LibraryScreen(
                            catalog = catalog,
                            localTracks = localTracks,
                            localScanning = localScanning,
                            playback = playback,
                            favorites = prefs.favoriteIds,
                            recentIds = prefs.history.map { it.trackId },
                            playlists = prefs.playlists,
                            offlineCache = offlineCache,
                            contentPadding = PaddingValues(bottom = bottomSpace),
                            onPlay = vm::play,
                            onToggleFavorite = vm::toggleFavorite,
                            onAddToPlaylist = { playlistTargetTrack = it },
                            onToggleOfflineCache = vm::toggleOfflineCache,
                            onAddToQueue = vm::enqueue,
                            onCreatePlaylist = { vm.createPlaylist(it) },
                            onRenamePlaylist = vm::renamePlaylist,
                            onDeletePlaylist = vm::deletePlaylist,
                            onRemoveFromPlaylist = vm::removeTrackFromPlaylist,
                            onScanLocalMusic = { vm.scanLocalMusic() },
                            onRefresh = vm::refresh,
                            sortOrder = prefs.librarySortOrder,
                            onSelectSortOrder = vm::setLibrarySortOrder,
                            durations = durations,
                            newTrackIds = prefs.pendingNewTrackIds,
                            onDismissNewTracks = vm::dismissNewTracksNotice,
                            playlistCacheProgress = playlistCacheProgress,
                            onCachePlaylistOffline = vm::cachePlaylistOffline,
                            onCancelPlaylistCache = vm::cancelPlaylistCache,
                        )
                    }
                    composable(Tab.SETTINGS.route) {
                        SettingsScreen(
                            prefs = prefs,
                            catalog = catalog,
                            offlineCache = offlineCache,
                            contentPadding = PaddingValues(bottom = bottomSpace),
                            cacheBytes = vm.cacheSizeBytes(),
                            onSelectSkin = vm::setThemeSkin,
                            onSyncIconChange = vm::setSyncLauncherIcon,
                            onSelectIcon = vm::setLauncherIcon,
                            onRefresh = vm::refresh,
                            onClearHistory = vm::clearHistory,
                            onClearOfflineAudioCache = vm::clearOfflineAudioCache,
                            onBuildBackupJson = vm::buildBackupJson,
                            onImportBackupJson = vm::importBackupJson,
                            onShowMessage = vm::postMessage,
                            sleepTimer = sleepTimer,
                            sleepNowMs = sleepNow,
                            onSetSleepTimer = vm::setSleepTimer,
                            updateChecking = updateChecking,
                            onCheckUpdates = vm::checkForUpdates,
                            onSetLyricFontSize = vm::setLyricFontSize,
                        )
                    }
                }
            }

            // 底部悬浮区：迷你播放条 + 液态玻璃底栏
            Column(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 8.dp)
                    .graphicsLayer { alpha = (1f - nowPlayingProgress.value * 2.2f).coerceIn(0f, 1f) },
            ) {
                if (playback.hasTrack) {
                    MiniPlayerBar(
                        state = playback,
                        onOpen = openNowPlaying,
                        onTogglePlayPause = { vm.player.togglePlayPause() },
                        onNext = { vm.player.skipNext() },
                    )
                    Spacer(Modifier.height(8.dp))
                }
                BottomGlassNav(
                    currentRoute = currentRoute,
                    onSelect = { tab ->
                        if (tab.route != currentRoute) {
                            nav.navigate(tab.route) {
                                popUpTo(Tab.HOME.route) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    },
                )
            }
        }

        // 背景压暗遮罩
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = nowPlayingProgress.value * 0.45f }
                .background(Color.Black),
        )

        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = bottomSpace),
        )

        if (showNowPlayingSheet) {
            val current = playback.currentTrack
            val key = current?.let { OfflineAudioCacheManager.safeTrackKey(it.id) }
            NowPlayingSheet(
                state = playback,
                lyrics = lyrics,
                visualMode = prefs.playerVisualMode,
                isFavorite = current != null && current.id in prefs.favoriteIds,
                isOfflineCached = key != null && key in offlineCache.cachedIds,
                isDownloading = key != null && key in offlineCache.downloadingIds,
                progress = { nowPlayingProgress.value },
                containerHeightPx = containerHeightPx,
                onDragDelta = { dy ->
                    val next = (nowPlayingProgress.value - dy / containerHeightPx).coerceIn(0f, 1f)
                    scope.launch { nowPlayingProgress.snapTo(next) }
                },
                onDragEnd = { velocityY ->
                    if (nowPlayingProgress.value < 0.78f || velocityY > 1100f) {
                        closeNowPlaying()
                    } else {
                        openNowPlaying()
                    }
                },
                onDragCancel = {
                    if (isNowPlayingOpen) openNowPlaying() else closeNowPlaying()
                },
                onDismiss = { closeNowPlaying() },
                onSelectVisualMode = vm::setPlayerVisualMode,
                onTogglePlayPause = { vm.player.togglePlayPause() },
                onSeek = { vm.player.seekTo(it) },
                onNext = { vm.player.skipNext() },
                onPrev = { vm.player.skipPrev() },
                onToggleShuffle = vm::toggleShuffle,
                onCycleRepeat = vm::cycleRepeat,
                onToggleFavorite = { current?.let { vm.toggleFavorite(it.id) } },
                onAddToPlaylist = { current?.let { playlistTargetTrack = it } },
                onToggleOfflineCache = { current?.let { vm.toggleOfflineCache(it) } },
                onPlayQueueItem = { vm.player.playQueueItem(it) },
                sleepTimer = sleepTimer,
                sleepNowMs = sleepNow,
                playbackSpeed = prefs.playbackSpeed,
                audioPreset = prefs.audioPreset,
                lyricFontSize = prefs.lyricFontSize,
                onSetSleepTimer = vm::setSleepTimer,
                onSetPlaybackSpeed = vm::setPlaybackSpeed,
                onSetAudioPreset = vm::setAudioPreset,
                onCycleLyricFontSize = { vm.setLyricFontSize(prefs.lyricFontSize.next()) },
                onShowMessage = vm::postMessage,
            )
        }

        playlistTargetTrack?.let { target ->
            AddToPlaylistSheet(
                track = target,
                playlists = prefs.playlists,
                onDismiss = { playlistTargetTrack = null },
                onSelectPlaylist = { pl -> vm.addTrackToPlaylist(pl.id, pl.name, target) },
                onCreateAndAdd = { newName -> vm.createPlaylist(newName, initialTrackId = target.id) },
            )
        }
    }

    updateDialog?.let { release ->
        com.ayer.starradio.ui.components.UpdateAvailableDialog(
            release = release,
            currentVersion = com.ayer.starradio.BuildConfig.VERSION_NAME,
            downloading = updateDownloading,
            downloadProgress = updateDownloadProgress,
            onDownload = vm::downloadAndInstallUpdate,
            onDismiss = vm::dismissUpdateDialog,
        )
    }
}

@Composable
private fun BottomGlassNav(currentRoute: String, onSelect: (Tab) -> Unit) {
    val palette = StarTheme.palette
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .liquidGlass(RoundedCornerShape(26.dp), strong = true)
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Tab.entries.forEach { tab ->
            val selected = tab.route == currentRoute
            Column(
                Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onSelect(tab) }
                    .padding(horizontal = 18.dp, vertical = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(tab.icon, contentDescription = tab.label, tint = if (selected) palette.accent else palette.onBackgroundMuted)
                Text(
                    tab.label,
                    color = if (selected) palette.accent else palette.onBackgroundMuted,
                    fontSize = 11.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                )
            }
        }
    }
}
