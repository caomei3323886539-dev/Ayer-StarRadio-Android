package com.ayer.starradio.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ayer.starradio.ui.components.BlurredBackdropCache
import com.ayer.starradio.ui.components.MiniPlayerBar
import com.ayer.starradio.ui.components.NowPlayingSheet
import com.ayer.starradio.ui.components.SplashOverlay
import com.ayer.starradio.ui.screens.HomeScreen
import com.ayer.starradio.ui.screens.LibraryScreen
import com.ayer.starradio.ui.screens.SettingsScreen
import com.ayer.starradio.ui.theme.StarRadioTheme
import com.ayer.starradio.ui.theme.StarTheme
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
    val catalog by vm.catalogState.collectAsStateWithLifecycle()
    val playback by vm.playback.collectAsStateWithLifecycle()
    val lyrics by vm.lyrics.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: Tab.HOME.route
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val openSpring = remember { spring<Float>(dampingRatio = 0.88f, stiffness = 380f) }
    val closeSpring = remember { spring<Float>(dampingRatio = 0.92f, stiffness = 420f) }
    // 当前曲目变化时提前预热模糊氛围背景，点开迷你播放器前就已在内存中
    val prewarmContext = LocalContext.current
    val currentCoverUrl = playback.currentTrack?.coverUrl
    LaunchedEffect(currentCoverUrl) {
        if (!currentCoverUrl.isNullOrBlank()) BlurredBackdropCache.get(prewarmContext, currentCoverUrl)
    }

    fun openNowPlaying() {
        if (!playback.hasTrack) return
        onNowPlayingOpenChange(true)
        scope.launch { nowPlayingProgress.animateTo(1f, openSpring) }
    }

    fun closeNowPlaying() {
        onNowPlayingOpenChange(false)
        scope.launch { nowPlayingProgress.animateTo(0f, closeSpring) }
    }

    BackHandler(enabled = isNowPlayingOpen) { closeNowPlaying() }

    LaunchedEffect(message) {
        message?.let { snackbar.showSnackbar(it); vm.consumeMessage() }
    }
    LaunchedEffect(playback.error) {
        playback.error?.let { snackbar.showSnackbar(it); vm.player.clearError() }
    }
    LaunchedEffect(playback.hasTrack) {
        if (!playback.hasTrack && (isNowPlayingOpen || nowPlayingProgress.value > 0f)) {
            onNowPlayingOpenChange(false)
            nowPlayingProgress.animateTo(0f, closeSpring)
        }
    }

    val recentIds = remember(prefs.history) { prefs.history.map { it.trackId } }
    val bottomSpace = if (playback.hasTrack) 150.dp else 84.dp
    val showNowPlayingOverlay by remember { derivedStateOf { nowPlayingProgress.value > 0.001f } }

    val mainShape = remember { RoundedCornerShape(20.dp) }

    // 底层纯黑背景，配合主界面缩小时的圆角与景深（Apple Music / iOS 风格）
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val containerHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // 主界面层：随播放页展开平滑缩放 1f -> 0.94f、顶部圆角 0dp -> 22dp、叠加柔和暗罩 0 -> 0.38f
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = nowPlayingProgress.value.coerceIn(0f, 1f)
                    val s = 1f - 0.06f * p
                    scaleX = s
                    scaleY = s
                    shape = mainShape
                    clip = p > 0.005f
                }
                .drawWithContent {
                    drawContent()
                    val p = nowPlayingProgress.value.coerceIn(0f, 1f)
                    if (p > 0.001f) {
                        drawRect(Color.Black.copy(alpha = 0.38f * p))
                    }
                },
        ) {
            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = { SnackbarHost(snackbar) },
                modifier = Modifier.background(palette.backgroundBrush),
            ) { inner ->
                Box(Modifier.fillMaxSize().background(palette.backgroundBrush)) {
                    val contentPadding = PaddingValues(
                        top = inner.calculateTopPadding(),
                        bottom = bottomSpace,
                    )
                    NavHost(
                        navController = navController,
                        startDestination = Tab.HOME.route,
                        modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
                    ) {
                        composable(Tab.HOME.route) {
                            HomeScreen(
                                catalog = catalog,
                                playback = playback,
                                favorites = prefs.favoriteIds,
                                recentIds = recentIds,
                                contentPadding = contentPadding,
                                onPlay = vm::play,
                                onToggleFavorite = vm::toggleFavorite,
                                onShuffleAll = {
                                    val all = catalog.tracks
                                    if (all.isNotEmpty()) {
                                        if (!playback.shuffleEnabled) vm.toggleShuffle()
                                        vm.play(all.random(), all)
                                    }
                                },
                            )
                        }
                        composable(Tab.LIBRARY.route) {
                            LibraryScreen(
                                catalog = catalog,
                                playback = playback,
                                favorites = prefs.favoriteIds,
                                recentIds = recentIds,
                                contentPadding = contentPadding,
                                onPlay = vm::play,
                                onToggleFavorite = vm::toggleFavorite,
                                onRefresh = vm::refresh,
                            )
                        }
                        composable(Tab.SETTINGS.route) {
                            val cacheBytes = remember(catalog.lastSyncMs, currentRoute) { vm.cacheSizeBytes() }
                            SettingsScreen(
                                prefs = prefs,
                                catalog = catalog,
                                contentPadding = contentPadding,
                                cacheBytes = cacheBytes,
                                onSelectSkin = vm::setThemeSkin,
                                onSyncIconChange = vm::setSyncLauncherIcon,
                                onSelectIcon = vm::setLauncherIcon,
                                onRefresh = vm::refresh,
                                onClearHistory = vm::clearHistory,
                            )
                        }
                    }

                    Column(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(bottom = 8.dp),
                    ) {
                        AnimatedVisibility(
                            visible = playback.hasTrack,
                            enter = slideInVertically { it },
                            exit = slideOutVertically { it },
                        ) {
                            MiniPlayerBar(
                                state = playback,
                                modifier = Modifier.graphicsLayer {
                                    val p = nowPlayingProgress.value.coerceIn(0f, 1f)
                                    val t = (p / 0.25f).coerceIn(0f, 1f)
                                    alpha = 1f - t
                                    translationY = t * 28.dp.toPx()
                                },
                                onOpen = { openNowPlaying() },
                                onTogglePlayPause = { vm.player.togglePlayPause() },
                                onNext = { vm.player.skipNext() },
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        BottomGlassNav(currentRoute = currentRoute) { tab ->
                            navController.navigate(tab.route) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    }
                }
            }
        }

        // 窗口内全屏正在播放覆层：仅在打开或动画进行中时组合，关闭态不拦截底部任何触摸
        if (playback.hasTrack && (isNowPlayingOpen || showNowPlayingOverlay)) {
            val current = playback.currentTrack
            NowPlayingSheet(
                state = playback,
                lyrics = lyrics,
                lyricOffsetMs = current?.let { prefs.lyricOffsetsMs[it.id] } ?: 0L,
                onAdjustLyricOffset = { delta -> current?.let { vm.adjustLyricOffset(it.id, delta) } },
                onResetLyricOffset = { current?.let { vm.resetLyricOffset(it.id) } },
                isFavorite = current != null && current.id in prefs.favoriteIds,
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
                onTogglePlayPause = { vm.player.togglePlayPause() },
                onSeek = { vm.player.seekTo(it) },
                onNext = { vm.player.skipNext() },
                onPrev = { vm.player.skipPrev() },
                onToggleShuffle = vm::toggleShuffle,
                onCycleRepeat = vm::cycleRepeat,
                onToggleFavorite = { current?.let { vm.toggleFavorite(it.id) } },
                onPlayQueueItem = { vm.player.playQueueItem(it) },
            )
        }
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
            ) {
                Icon(
                    tab.icon,
                    contentDescription = tab.label,
                    tint = if (selected) palette.accent else palette.onBackgroundMuted,
                    modifier = Modifier.size(24.dp),
                )
                Text(tab.label, color = if (selected) palette.accent else palette.onBackgroundMuted, fontSize = 11.sp)
            }
        }
    }
}
