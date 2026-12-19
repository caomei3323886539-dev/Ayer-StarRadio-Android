package com.ayer.starradio.ui.theme

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * AGSL（Android 13 / API 33+）：对已经模糊的背景做边缘折射（透镜感）并略微提升饱和度。
 * 通过 RenderEffect.createRuntimeShaderEffect 作用于节点自身内容。
 */
private const val LIQUID_GLASS_AGSL = """
uniform shader content;
uniform float2 resolution;
uniform float refraction;
uniform float saturation;

half4 main(float2 coord) {
    float2 uv = coord / resolution;
    float2 c = uv - float2(0.5, 0.5);
    float r = length(c) * 2.0;
    float edge = smoothstep(0.55, 1.0, r);
    float2 offset = c * edge * refraction * resolution.y * 0.08;
    half4 col = content.eval(coord - offset);
    half luma = dot(col.rgb, half3(0.2126, 0.7152, 0.0722));
    col.rgb = mix(half3(luma), col.rgb, half(saturation));
    return col;
}
"""

/**
 * 背景层 Liquid Glass 处理：用于只绘制背景（如放大模糊的封面）的节点，
 * 因为它会作用于该节点自身绘制的全部内容。
 * - API 33+：高斯模糊 ➜ AGSL RuntimeShader 折射/饱和度（createChainEffect）
 * - API 31–32：仅高斯模糊 RenderEffect.createBlurEffect
 * - API 26–30：不做模糊（由调用方叠加半透明色罩保证可读性）
 */
fun Modifier.liquidGlassBackdrop(radius: Dp = 48.dp, refraction: Float = 1f): Modifier = graphicsLayer {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val px = radius.toPx().coerceAtLeast(1f)
        val blur = RenderEffect.createBlurEffect(px, px, android.graphics.Shader.TileMode.CLAMP)
        renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            buildAgslChain(blur, size.width, size.height, refraction) ?: blur
        } else {
            blur
        }.asComposeRenderEffect()
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun buildAgslChain(blur: RenderEffect, width: Float, height: Float, refraction: Float): RenderEffect? = runCatching {
    val shader = RuntimeShader(LIQUID_GLASS_AGSL)
    shader.setFloatUniform("resolution", width.coerceAtLeast(1f), height.coerceAtLeast(1f))
    shader.setFloatUniform("refraction", refraction)
    shader.setFloatUniform("saturation", 1.25f)
    val refract = RenderEffect.createRuntimeShaderEffect(shader, "content")
    RenderEffect.createChainEffect(refract, blur)
}.getOrNull()

/**
 * Liquid Glass 前景表面：半透明玻璃填充 + 斜向光泽 + 顶部镜面高光描边。
 * API 33+ 额外用 AGSL 在玻璃表面叠加一层柔和的流动高光（只叠加，不采样/模糊内容，保证文字清晰）。
 * API 26–32 使用同样的半透明玻璃 + 高光描边作为优雅降级。
 */
fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(24.dp),
    fill: Color? = null,
    strong: Boolean = false,
    borderWidth: Dp = 1.dp,
): Modifier = composed {
    val palette = LocalStarPalette.current
    val baseFill = fill ?: if (strong) palette.glassFillStrong else palette.glassFill
    val sheen = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = if (palette.isDark) 0.16f else 0.35f),
            Color.White.copy(alpha = 0.02f),
            Color.Transparent,
        ),
        start = Offset.Zero,
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )
    val borderBrush = Brush.verticalGradient(listOf(palette.glassBorderTop, palette.glassBorderBottom))
    val shaderModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) Modifier.agslSheen() else Modifier
    this
        .clip(shape)
        .background(baseFill)
        .background(sheen)
        .then(shaderModifier)
        .border(borderWidth, borderBrush, shape)
}

private const val LIQUID_GLASS_SHEEN_AGSL = """
uniform float2 resolution;

half4 main(float2 coord) {
    float2 uv = coord / resolution;
    float band = 1.0 - smoothstep(0.0, 0.35, abs(uv.y - 0.08 - 0.12 * uv.x));
    float rim = smoothstep(0.92, 1.0, uv.y) * 0.06;
    float a = band * 0.07 + rim;
    return half4(half3(a), half(a));
}
"""

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun Modifier.agslSheen(): Modifier = composed {
    val shader = remember { runCatching { RuntimeShader(LIQUID_GLASS_SHEEN_AGSL) }.getOrNull() }
        ?: return@composed this
    val paint = remember { android.graphics.Paint() }
    drawWithCache {
        runCatching { shader.setFloatUniform("resolution", size.width.coerceAtLeast(1f), size.height.coerceAtLeast(1f)) }
        paint.shader = shader
        onDrawWithContent {
            drawContent()
            // 个别 GPU/驱动若在绘制阶段抛错，直接跳过高光叠加，绝不让界面崩溃
            runCatching {
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
                }
            }
        }
    }
}
