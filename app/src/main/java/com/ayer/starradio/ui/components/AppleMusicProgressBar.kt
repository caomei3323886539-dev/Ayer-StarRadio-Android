package com.ayer.starradio.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp

/**
 * Apple Music 风格进度条：纤细圆角胶囊轨道，无任何滑块/竖条。
 * - 静止时轨道高 6dp，拖动时平滑变粗到 10dp；
 * - 支持点击任意位置跳转与水平拖动 scrub；
 * - 触摸区域高度 32dp，便于手指操作。
 *
 * @param progress 当前进度 0..1
 * @param enabled 是否可交互（时长未知时禁用）
 * @param onScrub 拖动/按下过程中的实时进度回调（仅用于 UI 预览）
 * @param onScrubFinished 结束时回调最终进度，用于真正 seek
 */
@Composable
fun AppleMusicProgressBar(
    progress: Float,
    enabled: Boolean,
    onScrubStart: () -> Unit,
    onScrub: (Float) -> Unit,
    onScrubFinished: (Float) -> Unit,
    onScrubCancel: () -> Unit,
    modifier: Modifier = Modifier,
    trackColor: Color = Color.White.copy(alpha = 0.24f),
    fillColor: Color = Color.White.copy(alpha = 0.88f),
    scrubFillColor: Color = Color.White,
) {
    var scrubbing by remember { mutableStateOf(false) }
    var scrubValue by remember { mutableFloatStateOf(0f) }
    val currentProgress by rememberUpdatedState(progress.coerceIn(0f, 1f))
    val density = LocalDensity.current

    val trackHeight by animateDpAsState(if (scrubbing) 10.dp else 6.dp, label = "trackHeight")
    val activeFill by animateColorAsState(if (scrubbing) scrubFillColor else fillColor, label = "fillColor")
    val shown = if (scrubbing) scrubValue else currentProgress

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(32.dp)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = { offset ->
                        val f = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        scrubbing = true
                        scrubValue = f
                        onScrubStart()
                        onScrub(f)
                        val released = tryAwaitRelease()
                        scrubbing = false
                        if (released) onScrubFinished(f) else onScrubCancel()
                    },
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                var latest = 0f
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        latest = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        scrubbing = true
                        scrubValue = latest
                        onScrubStart()
                        onScrub(latest)
                    },
                    onHorizontalDrag = { change, _ ->
                        change.consume()
                        latest = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        scrubValue = latest
                        onScrub(latest)
                    },
                    onDragEnd = {
                        scrubbing = false
                        onScrubFinished(latest)
                    },
                    onDragCancel = {
                        scrubbing = false
                        onScrubCancel()
                    },
                )
            },
    ) {
        val h = with(density) { trackHeight.toPx() }
        val top = (size.height - h) / 2f
        val radius = CornerRadius(h / 2f, h / 2f)
        drawRoundRect(
            color = trackColor,
            topLeft = Offset(0f, top),
            size = Size(size.width, h),
            cornerRadius = radius,
        )
        val fillW = size.width * shown.coerceIn(0f, 1f)
        if (fillW > 0f) {
            drawRoundRect(
                color = activeFill,
                topLeft = Offset(0f, top),
                size = Size(fillW.coerceAtLeast(h).coerceAtMost(size.width), h),
                cornerRadius = radius,
            )
        }
    }
}
