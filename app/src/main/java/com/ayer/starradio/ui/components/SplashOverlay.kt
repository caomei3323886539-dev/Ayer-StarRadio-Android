package com.ayer.starradio.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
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
import androidx.compose.runtime.withFrameNanos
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

/** 与 res/values/colors.xml 中 @color/splash_bg 完全一致，保证与系统启动层零色差衔接。 */
private val UnifiedSplashBlue = Color(0xFF1B66EE)

/**
 * 与 Android 12+ 系统启动层无缝合一的网易云风格品牌启动页：
 * - 首帧先等待 2 个真实渲染帧（让冷启动底层主页组合与布局峰值过去），再执行 420ms 柔和淡入上浮，
 *   避免冷启动主线程卡顿吞掉动画帧而产生“突然蹦出”感；
 * - 停留 750ms 后，执行 380ms 缓出淡出 + 1.0 → 1.03 微缩放，完整播完后才卸载。
 */
@Composable
fun SplashOverlay(
    themeSkin: ThemeSkin,
    prefsLoaded: Boolean,
    onFinished: () -> Unit,
) {
    var ready by remember { mutableStateOf(prefsLoaded) }
    val ambientAlpha = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffsetDp = remember { Animatable(10f) }
    val exitAlpha = remember { Animatable(1f) }
    val exitScale = remember { Animatable(1.0f) }
    val blockThrough = remember { MutableInteractionSource() }

    LaunchedEffect(Unit) {
        if (!ready) {
            withTimeoutOrNull(100L) {
                snapshotFlow { prefsLoaded }.first { it }
            }
            ready = true
        }
        // 等 2 个渲染帧，避开冷启动首帧主线程布局峰值，让淡入动画真正丝滑可见
        withFrameNanos { }
        withFrameNanos { }

        val introJob = launch {
            launch { ambientAlpha.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
            launch { textAlpha.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
            launch { textOffsetDp.animateTo(0f, tween(420, easing = FastOutSlowInEasing)) }
        }
        introJob.join()

        delay(750L)

        val exitJob = launch {
            launch { exitAlpha.animateTo(0f, tween(380, easing = FastOutSlowInEasing)) }
            launch { exitScale.animateTo(1.03f, tween(380, easing = FastOutSlowInEasing)) }
        }
        exitJob.join()
        onFinished()
    }

    val isSletia = ready && themeSkin == ThemeSkin.SLETIA
    val sletiaBrush = remember {
        Brush.verticalGradient(listOf(Color(0xFFB0A8F1), Color(0xFF8A72D0), Color(0xFF4C327F)))
    }
    val defaultAmbientGlow = remember {
        Brush.radialGradient(listOf(Color(0xFF63B4FF).copy(alpha = 0.34f), Color.Transparent))
    }
    val sletiaAmbientGlow = remember {
        Brush.radialGradient(listOf(Color(0xFFE6DCFF).copy(alpha = 0.28f), Color.Transparent))
    }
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
            .background(UnifiedSplashBlue)
            .clickable(interactionSource = blockThrough, indication = null, onClick = {}),
    ) {
        if (isSletia) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = ambientAlpha.value }
                    .background(sletiaBrush),
            )
        } else {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(340.dp)
                    .graphicsLayer { alpha = ambientAlpha.value }
                    .background(defaultAmbientGlow, CircleShape),
            )
        }

        // 居中图标：精准锚定屏幕正中心，与系统启动层位置一致
        Box(
            modifier = Modifier.align(Alignment.Center),
            contentAlignment = Alignment.Center,
        ) {
            if (isSletia) {
                Box(
                    Modifier
                        .size(172.dp)
                        .graphicsLayer { alpha = ambientAlpha.value }
                        .background(sletiaAmbientGlow, CircleShape),
                )
            }
            Image(
                painter = painterResource(R.drawable.icon_preview_default),
                contentDescription = "星音电台",
                modifier = Modifier
                    .size(112.dp)
                    .shadow(18.dp, RoundedCornerShape(28.dp))
                    .clip(RoundedCornerShape(28.dp)),
            )
            if (isSletia) {
                Image(
                    painter = painterResource(R.drawable.icon_preview_sletia),
                    contentDescription = "星音电台 · 斯蕾缇娅主题",
                    modifier = Modifier
                        .size(112.dp)
                        .graphicsLayer { alpha = ambientAlpha.value }
                        .clip(RoundedCornerShape(28.dp)),
                )
            }
        }

        // 标题与副标题位于居中图标下方，纯 graphicsLayer 柔和淡入上浮
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .offset(y = 98.dp)
                .graphicsLayer {
                    alpha = textAlpha.value
                    translationY = textOffsetDp.value.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "星音电台",
                color = Color.White,
                fontSize = 26.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                color = Color.White.copy(alpha = 0.85f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = 0.8.sp,
            )
        }

        // 底部极简品牌落款
        Text(
            text = "AYER CONTINENT · STAR RADIO",
            color = Color.White.copy(alpha = 0.65f),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            letterSpacing = 2.2.sp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 26.dp)
                .graphicsLayer { alpha = textAlpha.value },
        )
    }
}
