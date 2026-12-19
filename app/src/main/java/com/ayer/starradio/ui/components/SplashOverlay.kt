package com.ayer.starradio.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ayer.starradio.R
import com.ayer.starradio.data.ThemeSkin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 网易云音乐风格的极简全屏品牌启动页（适配星蓝常态 / 斯蕾缇娅双主题）：
 * - 冷启动时展示约 1.3s（曲库与播放器在底层并行初始化），随后以 320ms 柔和淡出 + 微缩放进入主界面；
 * - 屏幕旋转/配置变更不会重复触发（由 ViewModel.showSplash 控制）。
 */
@Composable
fun SplashOverlay(
    themeSkin: ThemeSkin,
    prefsLoaded: Boolean,
    onFinished: () -> Unit,
) {
    var ready by remember { mutableStateOf(prefsLoaded) }
    val enterAlpha = remember { Animatable(0f) }
    val enterScale = remember { Animatable(0.90f) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1.0f) }
    val blockThrough = remember { MutableInteractionSource() }

    LaunchedEffect(Unit) {
        if (!ready) {
            withTimeoutOrNull(120L) {
                snapshotFlow { prefsLoaded }.first { it }
            }
            ready = true
        }
        val enterJob = launch {
            launch { enterAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing)) }
            launch { enterScale.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
        }
        delay(1280L)
        enterJob.join()
        val exitJob = launch {
            launch { exitAlpha.animateTo(0f, tween(320, easing = FastOutSlowInEasing)) }
            launch { exitScale.animateTo(1.04f, tween(320, easing = FastOutSlowInEasing)) }
        }
        exitJob.join()
        onFinished()
    }

    val isSletia = themeSkin == ThemeSkin.SLETIA
    val bgBrush = if (isSletia) {
        Brush.verticalGradient(listOf(Color(0xFFB0A8F1), Color(0xFF8A72D0), Color(0xFF4C327F)))
    } else {
        Brush.verticalGradient(listOf(Color(0xFF185CE0), Color(0xFF2E8BFF), Color(0xFF72C0FF)))
    }
    val glowColor = if (isSletia) Color(0xFFE6DCFF).copy(alpha = 0.28f) else Color(0xFFC8E9FF).copy(alpha = 0.30f)
    val iconRes = if (isSletia) R.drawable.icon_preview_sletia else R.drawable.icon_preview_default
    val subtitle = if (isSletia) "斯蕾缇娅主题 · 艾耶尔大陆电台" else "星界回响 · 艾耶尔大陆电台"

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = exitAlpha.value
                val s = exitScale.value
                scaleX = s
                scaleY = s
            }
            .background(if (ready) Color.Transparent else Color(0xFF0B1B33))
            .then(if (ready) Modifier.background(bgBrush) else Modifier)
            .clickable(interactionSource = blockThrough, indication = null, onClick = {}),
    ) {
        if (ready) {
            // 居中品牌图标与标题
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 44.dp)
                    .graphicsLayer {
                        alpha = enterAlpha.value
                        val s = enterScale.value
                        scaleX = s
                        scaleY = s
                    },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Box(
                        Modifier
                            .size(152.dp)
                            .background(Brush.radialGradient(listOf(glowColor, Color.Transparent)), CircleShape),
                    )
                    Image(
                        painter = painterResource(iconRes),
                        contentDescription = "星音电台",
                        modifier = Modifier
                            .size(104.dp)
                            .shadow(22.dp, RoundedCornerShape(26.dp))
                            .clip(RoundedCornerShape(26.dp)),
                    )
                }
                Spacer(Modifier.height(22.dp))
                Text(
                    text = "星音电台",
                    color = Color.White,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.sp,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.84f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.8.sp,
                )
            }

            // 底部极简品牌落款
            Text(
                text = "AYER CONTINENT · STAR RADIO",
                color = Color.White.copy(alpha = 0.62f),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 2.2.sp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 26.dp)
                    .graphicsLayer { alpha = enterAlpha.value },
            )
        }
    }
}
