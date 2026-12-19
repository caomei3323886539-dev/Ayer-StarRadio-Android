package com.ayer.starradio.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayer.starradio.BuildConfig
import com.ayer.starradio.R
import com.ayer.starradio.data.CatalogState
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
    contentPadding: PaddingValues,
    cacheBytes: Long,
    onSelectSkin: (ThemeSkin) -> Unit,
    onSyncIconChange: (Boolean) -> Unit,
    onSelectIcon: (ThemeSkin) -> Unit,
    onRefresh: () -> Unit,
    onClearHistory: () -> Unit,
) {
    val palette = StarTheme.palette
    val context = LocalContext.current
    val timeFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    val desiredIcon = if (prefs.syncLauncherIcon) prefs.themeSkin else prefs.launcherIconSkin
    val hasPendingIcon = remember(desiredIcon) { AppIconManager.hasPendingChange(context, desiredIcon) }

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
                        title = "斯蕾缇娅主题皮肤",
                        subtitle = "Concept U+ 立绘主题色",
                        iconRes = R.drawable.icon_preview_sletia,
                        selected = prefs.themeSkin == ThemeSkin.SLETIA,
                        onClick = { onSelectSkin(ThemeSkin.SLETIA) },
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("切换主题时同步更换桌面图标", color = palette.onBackground, fontSize = 15.sp)
                        Text("返回桌面后自动更新，不会中断当前播放", color = palette.onBackgroundMuted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = prefs.syncLauncherIcon,
                        onCheckedChange = onSyncIconChange,
                        colors = SwitchDefaults.colors(checkedTrackColor = palette.accent),
                    )
                }
                if (!prefs.syncLauncherIcon) {
                    Spacer(Modifier.height(8.dp))
                    Text("单独设置桌面图标", color = palette.onBackgroundMuted, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        IconChoice("常态图标", R.drawable.icon_preview_default, prefs.launcherIconSkin == ThemeSkin.DEFAULT) { onSelectIcon(ThemeSkin.DEFAULT) }
                        IconChoice("斯蕾缇娅图标", R.drawable.icon_preview_sletia, prefs.launcherIconSkin == ThemeSkin.SLETIA) { onSelectIcon(ThemeSkin.SLETIA) }
                    }
                }
                if (hasPendingIcon) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "已选择新桌面图标，返回桌面后图标将自动更新",
                        color = palette.accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }

        item {
            SettingsCard(title = "线上曲库同步") {
                InfoRow("曲目数量", "${catalog.tracks.size} 首")
                InfoRow("最近同步", catalog.lastSyncMs?.let { timeFmt.format(Date(it)) } ?: "尚未同步")
                InfoRow("曲库生成时间", catalog.catalog?.generatedAt ?: "—")
                InfoRow("当前数据", if (catalog.fromCache) "本地离线缓存" else "线上最新")
                catalog.error?.let { InfoRow("最近错误", it) }
                Spacer(Modifier.height(10.dp))
                Row(
                    Modifier
                        .liquidGlass(RoundedCornerShape(14.dp), strong = true)
                        .clickable(enabled = !catalog.isRefreshing, onClick = onRefresh)
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (catalog.isRefreshing) CircularProgressIndicator(Modifier.size(18.dp), color = palette.accent, strokeWidth = 2.dp)
                    else Icon(Icons.Rounded.Refresh, contentDescription = null, tint = palette.onBackground, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(if (catalog.isRefreshing) "同步中…" else "立即同步 tracks.json", color = palette.onBackground, fontSize = 14.sp)
                }
            }
        }

        item {
            SettingsCard(title = "缓存与记录") {
                InfoRow("曲库与歌词缓存", formatBytes(cacheBytes))
                InfoRow("收藏", "${prefs.favoriteIds.size} 首")
                InfoRow("最近播放", "${prefs.history.size} 条（最多 50 条）")
                Spacer(Modifier.height(8.dp))
                Text(
                    "清空最近播放记录",
                    color = palette.highlight,
                    fontSize = 14.sp,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(onClick = onClearHistory)
                        .padding(vertical = 6.dp),
                )
                Text("封面图片由 Coil 自动缓存；已缓存的曲库在离线时也会直接显示。", color = palette.onBackgroundMuted, fontSize = 12.sp)
            }
        }

        item {
            SettingsCard(title = "关于") {
                InfoRow("应用", "星音电台 Ayer Star Radio")
                InfoRow("版本", BuildConfig.VERSION_NAME)
                InfoRow("数据来源", "caomei3323886539-dev.github.io/Ayer-StarRadio")
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable () -> Unit) {
    val palette = StarTheme.palette
    Column(
        Modifier
            .fillMaxWidth()
            .liquidGlass(RoundedCornerShape(24.dp))
            .padding(16.dp),
    ) {
        Text(title, color = palette.onBackground, fontSize = 17.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(12.dp))
        content()
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val palette = StarTheme.palette
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, color = palette.onBackgroundMuted, fontSize = 14.sp, modifier = Modifier.width(110.dp))
        Text(value, color = palette.onBackground, fontSize = 14.sp, modifier = Modifier.weight(1f))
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
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier
            .clip(shape)
            .liquidGlass(shape, strong = selected)
            .then(if (selected) Modifier.border(2.dp, palette.accent, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            Image(
                painter = painterResource(iconRes),
                contentDescription = title,
                modifier = Modifier.size(76.dp).clip(RoundedCornerShape(18.dp)),
            )
            if (selected) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = "已选择",
                    tint = palette.accent,
                    modifier = Modifier.align(Alignment.TopEnd).size(22.dp),
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(title, color = palette.onBackground, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = palette.onBackgroundMuted, fontSize = 11.sp)
    }
}

@Composable
private fun IconChoice(label: String, iconRes: Int, selected: Boolean, onClick: () -> Unit) {
    val palette = StarTheme.palette
    Row(
        Modifier
            .clip(RoundedCornerShape(14.dp))
            .then(if (selected) Modifier.border(2.dp, palette.accent, RoundedCornerShape(14.dp)) else Modifier)
            .clickable(onClick = onClick)
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(iconRes), contentDescription = label, modifier = Modifier.size(36.dp).clip(RoundedCornerShape(9.dp)))
        Spacer(Modifier.width(8.dp))
        Text(label, color = if (selected) palette.accent else palette.onBackground, fontSize = 13.sp)
    }
}
