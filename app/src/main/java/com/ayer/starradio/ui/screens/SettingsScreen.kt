package com.ayer.starradio.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayer.starradio.BuildConfig
import com.ayer.starradio.R
import com.ayer.starradio.data.CatalogState
import com.ayer.starradio.data.OfflineCacheState
import com.ayer.starradio.data.ThemeSkin
import com.ayer.starradio.data.UserPreferences
import com.ayer.starradio.icon.AppIconManager
import com.ayer.starradio.ui.components.formatBytes
import com.ayer.starradio.ui.theme.StarTheme
import com.ayer.starradio.ui.theme.liquidGlass
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(
    prefs: UserPreferences,
    catalog: CatalogState,
    offlineCache: OfflineCacheState,
    contentPadding: PaddingValues,
    cacheBytes: Long,
    onSelectSkin: (ThemeSkin) -> Unit,
    onSyncIconChange: (Boolean) -> Unit,
    onSelectIcon: (ThemeSkin) -> Unit,
    onRefresh: () -> Unit,
    onClearHistory: () -> Unit,
    onClearOfflineAudioCache: () -> Unit,
    onBuildBackupJson: () -> String,
    onImportBackupJson: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    sleepTimer: com.ayer.starradio.playback.SleepTimerState = com.ayer.starradio.playback.SleepTimerState(),
    sleepNowMs: Long = 0L,
    onSetSleepTimer: (com.ayer.starradio.playback.SleepTimerOption) -> Unit = {},
    updateChecking: Boolean = false,
    onCheckUpdates: () -> Unit = {},
    onSetLyricFontSize: (com.ayer.starradio.data.LyricFontSize) -> Unit = {},
) {
    val palette = StarTheme.palette
    val context = LocalContext.current
    val timeFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val fileDateFmt = remember { SimpleDateFormat("yyyyMMdd", Locale.getDefault()) }
    val desiredIcon = if (prefs.syncLauncherIcon) prefs.themeSkin else prefs.launcherIconSkin
    val hasPendingIcon = remember(desiredIcon) { AppIconManager.hasPendingChange(context, desiredIcon) }
    var confirmClearAudio by remember { mutableStateOf(false) }
    var showSleepTimer by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            val payload = onBuildBackupJson()
            context.contentResolver.openOutputStream(uri)?.use { out ->
                out.write(payload.toByteArray(Charsets.UTF_8))
                out.flush()
            } ?: error("无法打开写入目标")
        }.onSuccess {
            onShowMessage("已导出 JSON 备份（收藏 ${prefs.favoriteIds.size} 首，歌单 ${prefs.playlists.size} 个）")
        }.onFailure { e ->
            onShowMessage("导出失败：${e.message ?: "写入异常"}")
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        runCatching {
            context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                ?: error("无法读取该文件")
        }.onSuccess { text ->
            onImportBackupJson(text)
        }.onFailure { e ->
            onShowMessage("读取备份失败：${e.message ?: "文件不可读"}")
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding() + 12.dp,
            bottom = contentPadding.calculateBottomPadding() + 16.dp,
            start = 16.dp,
            end = 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Text("设置", color = palette.onBackground, fontSize = 34.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 4.dp))
        }

        item {
            SettingsCard(title = "主题皮肤") {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    SkinPreviewCard(
                        title = "常态 · 星音蓝白",
                        subtitle = "Concept U 星轨电台标",
                        iconRes = R.drawable.icon_preview_default,
                        selected = prefs.themeSkin == ThemeSkin.DEFAULT,
                        onClick = { onSelectSkin(ThemeSkin.DEFAULT) },
                        modifier = Modifier.weight(1f),
                    )
                    SkinPreviewCard(
                        title = "斯蕾缇娅主题",
                        subtitle = "紫罗兰星云 · 绯红高光",
                        iconRes = R.drawable.icon_preview_sletia,
                        selected = prefs.themeSkin == ThemeSkin.SLETIA,
                        onClick = { onSelectSkin(ThemeSkin.SLETIA) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(10.dp))
                // 角色皮肤扩展槽位（仅预告，不触发主题或图标切换）
                com.ayer.starradio.ui.theme.CharacterSkinRegistry.upcomingSlots.forEach { slot ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, palette.glassBorderTop, RoundedCornerShape(14.dp))
                            .clickable { onShowMessage(com.ayer.starradio.ui.theme.CharacterSkinRegistry.UPCOMING_MESSAGE) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    androidx.compose.ui.graphics.Brush.linearGradient(
                                        listOf(Color(0x55B0A8F1), Color(0x338A72D0), Color(0x224C327F)),
                                    ),
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("✦", color = palette.onBackgroundMuted, fontSize = 16.sp)
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(slot.displayName, color = palette.onBackground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                "已上线：" + com.ayer.starradio.ui.theme.CharacterSkinRegistry.released.joinToString(" · ") { it.displayName },
                                color = palette.onBackgroundMuted, fontSize = 11.sp,
                            )
                        }
                    }
                }
            }
        }

        item {
            SettingsCard(title = "桌面应用图标") {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("随主题同步更换桌面图标", color = palette.onBackground, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                        Text("返回桌面时后台静默更新，不会闪退或中断播放", color = palette.onBackgroundMuted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = prefs.syncLauncherIcon,
                        onCheckedChange = onSyncIconChange,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = palette.accent),
                    )
                }
                if (hasPendingIcon) {
                    Spacer(Modifier.height(8.dp))
                    Text("已预约切换桌面图标，回到桌面后自动生效", color = palette.accent, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
                if (!prefs.syncLauncherIcon) {
                    Spacer(Modifier.height(12.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        SkinPreviewCard(
                            title = "常态图标",
                            subtitle = "星蓝极简标",
                            iconRes = R.drawable.icon_preview_default,
                            selected = prefs.launcherIconSkin == ThemeSkin.DEFAULT,
                            onClick = { onSelectIcon(ThemeSkin.DEFAULT) },
                            modifier = Modifier.weight(1f),
                        )
                        SkinPreviewCard(
                            title = "斯蕾缇娅图标",
                            subtitle = "星紫高光标",
                            iconRes = R.drawable.icon_preview_sletia,
                            selected = prefs.launcherIconSkin == ThemeSkin.SLETIA,
                            onClick = { onSelectIcon(ThemeSkin.SLETIA) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        item {
            SettingsCard(title = "数据备份与互通") {
                InfoRow("当前存档", "收藏 ${prefs.favoriteIds.size} 首 · 歌单 ${prefs.playlists.size} 个 · 最近 ${prefs.history.size} 条")
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .liquidGlass(RoundedCornerShape(14.dp))
                            .clickable {
                                val defaultName = "ayer-starradio-backup-${fileDateFmt.format(Date())}.json"
                                exportLauncher.launch(defaultName)
                            }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Rounded.Upload, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("导出 JSON", color = palette.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Row(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .liquidGlass(RoundedCornerShape(14.dp))
                            .clickable { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }
                            .padding(horizontal = 12.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        Icon(Icons.Rounded.Download, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("导入 JSON", color = palette.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("支持导出标准 UTF-8 备份及导入网页版收藏/歌单 JSON，导入将自动去重合并。", color = palette.onBackgroundMuted, fontSize = 11.sp)
            }
        }

        item {
            SettingsCard(title = "曲库同步与离线缓存") {
                InfoRow("线上曲库曲目", "${catalog.tracks.size} 首")
                InfoRow("最近同步时间", catalog.lastSyncMs?.let { timeFmt.format(Date(it)) } ?: "尚未同步")
                InfoRow("曲库与歌词缓存", formatBytes(cacheBytes))
                InfoRow("离线音频缓存", "${offlineCache.cachedCount} 首（${formatBytes(offlineCache.totalBytes)}）")
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onRefresh)
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (catalog.isRefreshing) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = palette.accent, strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = palette.accent, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(if (catalog.isRefreshing) "同步中…" else "立即同步 tracks.json", color = palette.onBackground, fontSize = 14.sp)
                }
                if (offlineCache.cachedCount > 0) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { confirmClearAudio = true }
                            .padding(vertical = 10.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null, tint = palette.highlight, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("清理全部离线音频缓存（${formatBytes(offlineCache.totalBytes)}）", color = palette.highlight, fontSize = 14.sp)
                    }
                }
                if (prefs.history.isNotEmpty()) {
                    Text(
                        "清空最近播放记录（${prefs.history.size} 条）",
                        color = palette.onBackgroundMuted,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onClearHistory)
                            .padding(vertical = 8.dp, horizontal = 8.dp),
                    )
                }
            }
        }

        item {
            SettingsCard(title = "播放与歌词") {
                val sleepText = com.ayer.starradio.playback.SleepTimerState.describe(sleepTimer, sleepNowMs)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showSleepTimer = true }
                        .padding(vertical = 10.dp, horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("睡眠定时关闭", color = palette.onBackground, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Text(sleepText ?: "未开启", color = if (sleepText != null) palette.accent else palette.onBackgroundMuted, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Spacer(Modifier.height(8.dp))
                Text("歌词字号", color = palette.onBackground, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 8.dp))
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    com.ayer.starradio.data.LyricFontSize.entries.forEach { size ->
                        com.ayer.starradio.ui.components.ChoicePill(
                            text = size.label,
                            selected = prefs.lyricFontSize == size,
                            modifier = Modifier.weight(1f),
                        ) { onSetLyricFontSize(size) }
                    }
                }
                Spacer(Modifier.height(6.dp))
                InfoRow("播放倍速", prefs.playbackSpeed.label)
                InfoRow("音效预设", prefs.audioPreset.label)
                Text("倍速与音效可在全屏播放页底部「倍速与音效」中调整。", color = palette.onBackgroundMuted, fontSize = 11.sp, modifier = Modifier.padding(horizontal = 8.dp))
            }
        }

        item {
            SettingsCard(title = "版本与更新") {
                InfoRow("当前版本", "v" + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")")
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .liquidGlass(RoundedCornerShape(14.dp))
                        .clickable(enabled = !updateChecking, onClick = onCheckUpdates)
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    if (updateChecking) {
                        CircularProgressIndicator(Modifier.size(18.dp), color = palette.accent, strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("正在检查更新…", color = palette.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    } else {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("检查更新", color = palette.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text("从 GitHub Releases 获取最新版本；国内网络会自动尝试 HTTPS 镜像。启动时会静默检查一次，发现新版本后可在应用内下载、校验并安装。", color = palette.onBackgroundMuted, fontSize = 11.sp)
            }
        }

        item {
            SettingsCard(title = "关于星音电台") {
                InfoRow("应用版本", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
                InfoRow("数据来源", "多 CDN 自动优选（jsDelivr / gh-proxy / GitHub Pages）")
                InfoRow("播放引擎", "AndroidX Media3 ExoPlayer + 原生桌面微件")
            }
        }
    }

    if (showSleepTimer) {
        com.ayer.starradio.ui.components.SleepTimerSheet(
            state = sleepTimer,
            nowMs = sleepNowMs,
            onSelect = onSetSleepTimer,
            onDismiss = { showSleepTimer = false },
        )
    }

    if (confirmClearAudio) {
        AlertDialog(
            onDismissRequest = { confirmClearAudio = false },
            title = { Text("清理离线音频缓存", fontWeight = FontWeight.Bold) },
            text = { Text("将删除本地已缓存的 ${offlineCache.cachedCount} 首歌曲（${formatBytes(offlineCache.totalBytes)}），联网后可随时重新缓存。") },
            confirmButton = {
                TextButton(onClick = {
                    onClearOfflineAudioCache()
                    confirmClearAudio = false
                }) { Text("确认清理", color = Color(0xFFE04556), fontWeight = FontWeight.SemiBold) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAudio = false }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    val palette = StarTheme.palette
    Column(
        Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(22.dp))
            .padding(16.dp),
    ) {
        Text(title, color = palette.onBackground, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun SkinPreviewCard(
    title: String,
    subtitle: String,
    iconRes: Int,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = StarTheme.palette
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) palette.accent else palette.glassBorderTop,
                shape = RoundedCornerShape(18.dp),
            )
            .clickable(onClick = onClick)
            .padding(12.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
            Image(
                painter = painterResource(iconRes),
                contentDescription = title,
                modifier = Modifier.size(68.dp).clip(RoundedCornerShape(16.dp)),
            )
            Spacer(Modifier.height(8.dp))
            Text(title, color = palette.onBackground, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = palette.onBackgroundMuted, fontSize = 11.sp)
        }
        if (selected) {
            Icon(
                Icons.Rounded.CheckCircle,
                contentDescription = "已选择",
                tint = palette.accent,
                modifier = Modifier.align(Alignment.TopEnd).size(20.dp),
            )
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val palette = StarTheme.palette
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, color = palette.onBackgroundMuted, fontSize = 13.sp)
        Spacer(Modifier.width(12.dp))
        Text(value, color = palette.onBackground, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
