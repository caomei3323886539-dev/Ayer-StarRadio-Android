package com.ayer.starradio.ui.components

import androidx.compose.runtime.collectAsState

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayer.starradio.data.LyricLine
import com.ayer.starradio.data.ReleaseInfo
import com.ayer.starradio.data.Track
import com.ayer.starradio.playback.AudioEffectsManager
import com.ayer.starradio.playback.AudioPreset
import com.ayer.starradio.playback.PlaybackSpeed
import com.ayer.starradio.playback.SleepTimerMode
import com.ayer.starradio.playback.SleepTimerOption
import com.ayer.starradio.playback.SleepTimerState
import com.ayer.starradio.ui.theme.StarTheme
import com.ayer.starradio.ui.theme.liquidGlass
import kotlinx.coroutines.launch

/** 睡眠定时状态的展示文案 */
fun sleepTimerLabel(state: SleepTimerState, nowMs: Long): String? = SleepTimerState.describe(state, nowMs)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerSheet(
    state: SleepTimerState,
    nowMs: Long,
    onSelect: (SleepTimerOption) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = StarTheme.palette
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = palette.backgroundMid) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = palette.accent, modifier = Modifier.size(22.dp))
                Spacer(Modifier.width(8.dp))
                Text("睡眠定时关闭", color = palette.onBackground, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                when (state.mode) {
                    SleepTimerMode.OFF -> "选择定时时长，到点后将平滑暂停播放"
                    SleepTimerMode.END_OF_TRACK -> "当前：本曲结束后停止"
                    SleepTimerMode.COUNTDOWN -> "剩余 " + SleepTimerState.formatRemaining(state.remainingMs(nowMs))
                },
                color = palette.onBackgroundMuted,
                fontSize = 13.sp,
            )
            Spacer(Modifier.height(12.dp))
            SleepTimerOption.entries.forEach { option ->
                val selected = when (option) {
                    SleepTimerOption.OFF -> state.mode == SleepTimerMode.OFF
                    SleepTimerOption.END_OF_TRACK -> state.mode == SleepTimerMode.END_OF_TRACK
                    else -> state.mode == SleepTimerMode.COUNTDOWN && state.totalMs == (option.minutes ?: 0) * 60_000L
                }
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .liquidGlass(RoundedCornerShape(14.dp))
                        .clickable {
                            onSelect(option)
                            onDismiss()
                        }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(option.label, color = palette.onBackground, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    if (selected) Icon(Icons.Rounded.Check, contentDescription = "当前选择", tint = palette.accent)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpeedAndEffectsSheet(
    speed: PlaybackSpeed,
    preset: AudioPreset,
    onSelectSpeed: (PlaybackSpeed) -> Unit,
    onSelectPreset: (AudioPreset) -> Unit,
    onDismiss: () -> Unit,
) {
    val palette = StarTheme.palette
    val supported by collectAsStateCompat(AudioEffectsManager.supported)
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = palette.backgroundMid) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 28.dp)) {
            Text("倍速与音效", color = palette.onBackground, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            Text("播放倍速", color = palette.onBackgroundMuted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PlaybackSpeed.entries.forEach { s ->
                    ChoicePill(text = s.label, selected = s == speed, modifier = Modifier.weight(1f)) { onSelectSpeed(s) }
                }
            }
            Spacer(Modifier.height(18.dp))
            Text("音效预设", color = palette.onBackgroundMuted, fontSize = 13.sp)
            Spacer(Modifier.height(8.dp))
            AudioPreset.entries.forEach { p ->
                val selected = p == preset
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .liquidGlass(RoundedCornerShape(14.dp))
                        .clickable { onSelectPreset(p) }
                        .padding(horizontal = 16.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(p.label, color = palette.onBackground, fontSize = 15.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                        Text(p.description, color = palette.onBackgroundMuted, fontSize = 11.sp)
                    }
                    if (selected) Icon(Icons.Rounded.Check, contentDescription = "当前音效", tint = palette.accent)
                }
            }
            if (supported == false) {
                Spacer(Modifier.height(6.dp))
                Text("当前设备不支持系统均衡器，已自动保持原声播放。", color = palette.onBackgroundMuted, fontSize = 11.sp)
            }
        }
    }
}

@Composable
private fun collectAsStateCompat(flow: kotlinx.coroutines.flow.StateFlow<Boolean?>): androidx.compose.runtime.State<Boolean?> =
    flow.collectAsState()

@Composable
fun ChoicePill(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val palette = StarTheme.palette
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) palette.accent else Color.Transparent)
            .then(if (selected) Modifier else Modifier.liquidGlass(RoundedCornerShape(50)))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = if (selected) Color.White else palette.onBackground,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
fun UpdateAvailableDialog(
    release: ReleaseInfo,
    currentVersion: String,
    downloading: Boolean = false,
    downloadProgress: Float = 0f,
    onDownload: () -> Unit = {},
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val palette = StarTheme.palette
    AlertDialog(
        onDismissRequest = { if (!downloading) onDismiss() },
        title = { Text("发现新版本 " + release.tagName, fontWeight = FontWeight.Bold) },
        text = {
            Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                Text("当前版本 v" + currentVersion, color = palette.onBackgroundMuted, fontSize = 12.sp)
                Spacer(Modifier.height(8.dp))
                Text("更新日志", fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                Spacer(Modifier.height(4.dp))
                Text(
                    release.body.ifBlank { "本次发布未填写更新日志，可前往 Release 页面查看详情。" },
                    fontSize = 13.sp,
                )
                if (downloading) {
                    Spacer(Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { downloadProgress.coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth(),
                        color = palette.accent,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "正在下载并校验安装包… " + (downloadProgress * 100).toInt() + "%",
                        color = palette.onBackgroundMuted,
                        fontSize = 12.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !downloading,
                onClick = {
                    if (!release.apkUrl.isNullOrBlank()) {
                        onDownload()
                    } else {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(release.downloadUrl)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                        onDismiss()
                    }
                },
            ) {
                Icon(Icons.Rounded.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text(if (downloading) "正在下载…" else "前往下载 APK", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(enabled = !downloading, onClick = onDismiss) { Text("稍后再说") }
        },
    )
}

/** 首页 / 资料库顶部的新歌上架玻璃胶囊提示条 */
@Composable
fun NewTracksNoticePill(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val palette = StarTheme.palette
    if (count <= 0) return
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(RoundedCornerShape(50))
            .liquidGlass(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(Color(0xFFE0455E)))
        Spacer(Modifier.width(10.dp))
        Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = palette.accent, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            "发现 " + count + " 首新歌上架",
            color = palette.onBackground,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f),
        )
        Text("查看", color = palette.accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** 双语歌词分享卡片弹窗：勾选 1–4 句、实时预览、复制文本或生成卡片分享。 */
@Composable
fun LyricShareDialog(
    track: Track,
    lines: List<LyricLine>,
    initialSelection: Set<Int>,
    onMessage: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val palette = StarTheme.palette
    val scope = rememberCoroutineScope()
    var selected by remember { mutableStateOf(initialSelection) }
    var preview by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var generating by remember { mutableStateOf(false) }
    var backdrop by remember(track.coverUrl) { mutableStateOf(BlurredBackdropCache.peekBackdrop(track.coverUrl)) }

    val chosen = LyricShareFormatter.selectedLines(lines, selected)

    LaunchedEffect(track.coverUrl) {
        if (backdrop == null && !track.coverUrl.isNullOrBlank()) {
            backdrop = BlurredBackdropCache.getBackdrop(context, track.coverUrl)
        }
    }
    LaunchedEffect(selected, backdrop) {
        if (chosen.isEmpty()) {
            preview = null
            return@LaunchedEffect
        }
        val cover = LyricShareCardRenderer.loadCover(context, track.coverUrl)
        val primary = backdrop?.primaryColor?.let { c ->
            android.graphics.Color.rgb((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
        } ?: android.graphics.Color.rgb(23, 53, 110)
        val accent = backdrop?.accentColor?.let { c ->
            android.graphics.Color.rgb((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt())
        } ?: android.graphics.Color.rgb(138, 196, 255)
        preview = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            runCatching { LyricShareCardRenderer.render(track, chosen, cover, primary, accent) }.getOrNull()
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("歌词卡片 · 分享", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("勾选 1–4 句中日双语歌词（已选 " + selected.size + " / 4）", fontSize = 12.sp, color = palette.onBackgroundMuted)
                Spacer(Modifier.height(6.dp))
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 190.dp)) {
                    itemsIndexed(lines) { index, line ->
                        val checked = index in selected
                        val enabled = checked || selected.size < LyricShareFormatter.MAX_SELECTED_LINES
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (checked) palette.accent.copy(alpha = 0.14f) else Color.Transparent)
                                .clickable(enabled = enabled || checked) {
                                    selected = LyricShareFormatter.toggleSelection(selected, index, lines.size)
                                }
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(
                                checked = checked,
                                onCheckedChange = null,
                                enabled = enabled,
                                colors = CheckboxDefaults.colors(checkedColor = palette.accent),
                            )
                            Column(Modifier.weight(1f)) {
                                if (line.text.isNotBlank()) {
                                    Text(line.text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                if (!line.translation.isNullOrBlank()) {
                                    Text(line.translation, fontSize = 12.sp, color = palette.onBackgroundMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Brush.verticalGradient(listOf(palette.accent.copy(alpha = 0.12f), Color.Transparent)))
                        .border(1.dp, palette.glassBorderTop, RoundedCornerShape(16.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = preview
                    when {
                        chosen.isEmpty() -> Text("请至少勾选 1 句歌词", fontSize = 13.sp, color = palette.onBackgroundMuted)
                        bmp != null -> Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "歌词卡片预览",
                            modifier = Modifier.height(208.dp).clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Fit,
                        )
                        else -> CircularProgressIndicator(Modifier.size(24.dp), color = palette.accent, strokeWidth = 2.dp)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = chosen.isNotEmpty() && !generating,
                onClick = {
                    generating = true
                    scope.launch {
                        val result = runCatching {
                            val cover = LyricShareCardRenderer.loadCover(context, track.coverUrl)
                            val bmp = preview ?: LyricShareCardRenderer.render(
                                track, chosen, cover,
                                android.graphics.Color.rgb(23, 53, 110), android.graphics.Color.rgb(138, 196, 255),
                            )
                            val file = LyricShareCardRenderer.saveToCache(context, bmp)
                            LyricShareCardRenderer.shareImage(context, file, LyricShareFormatter.formatShareText(track, chosen))
                        }
                        generating = false
                        result.onFailure { onMessage("生成分享卡片失败：" + (it.message ?: "未知错误")) }
                        if (result.isSuccess) onDismiss()
                    }
                },
            ) {
                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("生成卡片并分享", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    enabled = chosen.isNotEmpty(),
                    onClick = {
                        LyricShareCardRenderer.copyText(context, LyricShareFormatter.formatShareText(track, chosen))
                        onMessage("已复制歌词文本")
                    },
                ) {
                    Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("复制歌词文本")
                }
                TextButton(onClick = onDismiss) { Text("关闭") }
            }
        },
    )
}
