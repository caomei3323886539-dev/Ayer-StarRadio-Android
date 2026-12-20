package com.ayer.starradio.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/**
 * 独立精细绘制的黑胶唱片 + 金属质感唱针视图：
 * - 外圈磨砂玻璃托盘描边 + 暗黑胶片同心微纹 + 对角斜向高光反光 + 圆形封面贴纸 + 中心金属轴孔；
 * - 使用 withFrameNanos + graphicsLayer { rotationZ } 驱动旋转（约 22°/秒），暂停时原地停住，
 *   继续播放时从当前角度无缝续转，全程零重组、保持 60/120fps 顺滑；
 * - 右上方金属唱针随 isPlaying 平滑落针 / 抬针归位。
 */
@Composable
fun VinylTurntable(
    coverUrl: String?,
    isPlaying: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    var rotationDeg by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(isPlaying) {
        if (!isPlaying) return@LaunchedEffect
        var lastNanos = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val dtSec = ((now - lastNanos).coerceIn(0L, 64_000_000L)) / 1_000_000_000f
            lastNanos = now
            rotationDeg = (rotationDeg + dtSec * 24f) % 360f
        }
    }

    val tonearmAngle by animateFloatAsState(
        targetValue = if (isPlaying) 23f else 0f,
        animationSpec = tween(durationMillis = 480, easing = FastOutSlowInEasing),
        label = "tonearmAngle",
    )

    BoxWithConstraints(
        modifier = modifier.aspectRatio(1f),
        contentAlignment = Alignment.Center,
    ) {
        val discSize = maxWidth * 0.84f

        // 外圈微弱环境流光与玻璃托盘圈
        Box(
            modifier = Modifier
                .size(discSize + 18.dp)
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            accentColor.copy(alpha = 0.24f),
                            Color.White.copy(alpha = 0.08f),
                            Color.Transparent,
                        ),
                    ),
                )
                .border(1.2.dp, Color.White.copy(alpha = 0.22f), CircleShape),
        )

        // 旋转黑胶主体（纯 GPU rotationZ）
        Box(
            modifier = Modifier
                .size(discSize)
                .shadow(26.dp, CircleShape, ambientColor = Color.Black, spotColor = Color.Black)
                .graphicsLayer { rotationZ = rotationDeg },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val r = size.minDimension / 2f
                val center = Offset(size.width / 2f, size.height / 2f)

                // 黑胶底盘深色径向渐变
                drawCircle(
                    brush = Brush.radialGradient(
                        0.0f to Color(0xFF1F222A),
                        0.55f to Color(0xFF111319),
                        0.92f to Color(0xFF0A0C10),
                        1.0f to Color(0xFF1C2029),
                        center = center,
                        radius = r,
                    ),
                    radius = r,
                    center = center,
                )

                // 对角金属反光高光（经典黑胶光束）
                drawCircle(
                    brush = Brush.sweepGradient(
                        0.00f to Color.Transparent,
                        0.10f to Color.White.copy(alpha = 0.14f),
                        0.18f to Color.Transparent,
                        0.50f to Color.Transparent,
                        0.60f to Color.White.copy(alpha = 0.12f),
                        0.68f to Color.Transparent,
                        1.00f to Color.Transparent,
                        center = center,
                    ),
                    radius = r * 0.96f,
                    center = center,
                )

                // 同心精细唱片纹路
                val grooveCount = 18
                for (i in 1..grooveCount) {
                    val frac = 0.44f + (i.toFloat() / grooveCount) * 0.51f
                    drawCircle(
                        color = if (i % 3 == 0) Color.White.copy(alpha = 0.08f) else Color.White.copy(alpha = 0.04f),
                        radius = r * frac,
                        center = center,
                        style = Stroke(width = if (i % 4 == 0) 1.2f else 0.7f),
                    )
                }

                // 外圈高光描边
                drawCircle(
                    color = Color.White.copy(alpha = 0.18f),
                    radius = r - 1.5f,
                    center = center,
                    style = Stroke(width = 2.4f),
                )
            }

            // 中心圆形专辑封面贴纸
            Box(
                modifier = Modifier
                    .size(discSize * 0.46f)
                    .clip(CircleShape)
                    .border(2.5.dp, Color.White.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                CoverArt(
                    url = coverUrl,
                    modifier = Modifier.fillMaxSize(),
                    corner = 999.dp,
                )
                // 中心金属轴孔
                Box(
                    modifier = Modifier
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF0E1118))
                        .border(2.dp, Color.White.copy(alpha = 0.65f), CircleShape),
                )
            }
        }

        // 右上方金属质感唱针：随 isPlaying 平滑落针 / 抬针
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .offset(x = (-6).dp, y = (-6).dp)
                .size(width = 96.dp, height = 148.dp)
                .graphicsLayer {
                    transformOrigin = TransformOrigin(0.76f, 0.16f)
                    rotationZ = tonearmAngle
                },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val pivot = Offset(size.width * 0.76f, size.height * 0.16f)
                val elbow = Offset(size.width * 0.68f, size.height * 0.60f)
                val tip = Offset(size.width * 0.34f, size.height * 0.84f)

                // 唱臂阴影
                drawLine(
                    color = Color.Black.copy(alpha = 0.38f),
                    start = pivot + Offset(3f, 5f),
                    end = elbow + Offset(3f, 5f),
                    strokeWidth = 10f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color.Black.copy(alpha = 0.38f),
                    start = elbow + Offset(3f, 5f),
                    end = tip + Offset(3f, 5f),
                    strokeWidth = 9f,
                    cap = StrokeCap.Round,
                )

                // 金属拉丝主臂
                val armBrush = Brush.linearGradient(
                    listOf(Color(0xFFF3F6FC), Color(0xFFAAB6CE), Color(0xFFE7EEF9)),
                    start = pivot,
                    end = tip,
                )
                drawLine(armBrush, start = pivot, end = elbow, strokeWidth = 8.5f, cap = StrokeCap.Round)
                drawLine(armBrush, start = elbow, end = tip, strokeWidth = 7.5f, cap = StrokeCap.Round)

                // 唱头壳（Headshell）
                drawLine(
                    color = Color(0xFF1F2738),
                    start = Offset(tip.x + 14f, tip.y - 10f),
                    end = tip,
                    strokeWidth = 18f,
                    cap = StrokeCap.Round,
                )
                drawCircle(color = accentColor.copy(alpha = 0.9f), radius = 4.5f, center = tip)

                // 顶部金属旋转基座 + 轴承高光
                drawCircle(color = Color.Black.copy(alpha = 0.4f), radius = 24f, center = pivot + Offset(2f, 4f))
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0xFFF7FAFF), Color(0xFFB5C0D6), Color(0xFF475066)),
                        center = pivot - Offset(5f, 5f),
                        radius = 26f,
                    ),
                    radius = 22f,
                    center = pivot,
                )
                drawCircle(color = Color(0xFF1B2230), radius = 8f, center = pivot)
                drawCircle(color = Color.White.copy(alpha = 0.8f), radius = 3.2f, center = pivot)
            }
        }
    }
}
