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
 * - 底色首帧即与 @color/splash_bg (#1B66EE) 完全一致，图标精准锚定在屏幕正中心，零跳变；
 * - 常态主题：仅柔和浮现微弱星光径向光晕与品牌标题/落款；
 * - 斯蕾缇娅主题：从 #1B66EE 平滑交叉淡入（260ms）到斯蕾缇娅紫罗兰渐变与专属图标，绝不硬切；
 * - 总时长约 1.05s，随后 280ms 缓出淡出进入主页。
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
    val blockThrough = remember { MutableInteractionSource() }

    LaunchedEffect(Unit) {
        if (!ready) {
            withTimeoutOrNull(100L) {
                snapshotFlow { prefsLoaded }.first { it }
            }
            ready = true
        }
        val introJob = launch {
            launch { ambientAlpha.animateTo(1f, tween(340, easing = FastOutSlowInEasing)) }
            launch { textAlpha.animateTo(1f, tween(280, easing = FastOutSlowInEasing)) }
            launch { textOffsetDp.animateTo(0f, tween(280, easing = FastOutSlowInEasing)) }
        }
        delay(1050L)
        introJob.join()
        exitAlpha.animateTo(0f, tween(280, easing = FastOutSlowInEasing))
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
            .graphicsLayer { alpha = exitAlpha.value }
            .background(UnifiedSplashBlue)
            .clickable(interactionSource = blockThrough, indication = null, onClick = {}),
    ) {
        // 斯蕾缇娅主题：从统一蓝底平滑交叉淡入紫罗兰渐变，杜绝硬切
        if (isSletia) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = ambientAlpha.value }
                    .background(sletiaBrush),
            )
        } else {
            // 常态主题：在 #1B66EE 底色上柔和浮现一点星光径向光晕
            Box(
                Modifier
                    .align(Alignment.Center)
                    .size(340.dp)
                    .graphicsLayer { alpha = ambientAlpha.value }
                    .background(defaultAmbientGlow, CircleShape),
            )
        }

        // 居中图标：精准锚定屏幕正中心，与系统启动层图标位置一致
        Box(
            modifier = Modifier.align(Alignment.Center),
            contentAlignment = Alignment.Center,
        ) {
            if (isSletia) {
                Box(
                    Modifier
                        .size(164.dp)
                        .graphicsLayer { alpha = ambientAlpha.value }
                        .background(sletiaAmbientGlow, CircleShape),
                )
            }
            Image(
                painter = painterResource(R.drawable.icon_preview_default),
                contentDescription = "星音电台",
                modifier = Modifier
                    .size(104.dp)
                    .shadow(18.dp, RoundedCornerShape(26.dp))
                    .clip(RoundedCornerShape(26.dp)),
            )
            if (isSletia) {
                Image(
                    painter = painterResource(R.drawable.icon_preview_sletia),
                    contentDescription = "星音电台 · 斯蕾缇娅主题",
                    modifier = Modifier
                        .size(104.dp)
                        .graphicsLayer { alpha = ambientAlpha.value }
                        .clip(RoundedCornerShape(26.dp)),
                )
            }
        }

        // 标题与副标题位于居中图标下方，柔和淡入上浮
        if (ready) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .offset(y = 92.dp)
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
}
