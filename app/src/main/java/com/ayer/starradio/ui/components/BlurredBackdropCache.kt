package com.ayer.starradio.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.max

data class CoverBackdrop(
    val bitmap: ImageBitmap,
    val primaryColor: Color,
    val accentColor: Color,
)

/**
 * 正在播放页的氛围背景与取色缓存：
 * - 把封面缩到 64×64，在后台线程做一次快速盒式模糊并轻量采样提取主色与点缀色；
 * - 播放页展开/收起动画期间只拉伸绘制这张预模糊小图，零逐帧 GPU 模糊、零背景“弹出”；
 * - 提取出的主色会自动限制亮度范围，保证在任何亮色封面下白色文字与控件依然清晰高对比。
 */
object BlurredBackdropCache {
    private const val SIZE = 64
    private const val RADIUS = 7
    private const val PASSES = 3

    private val cache = LruCache<String, CoverBackdrop>(16)
    private val locks = HashMap<String, Mutex>()

    fun peek(url: String?): ImageBitmap? = peekBackdrop(url)?.bitmap

    fun peekBackdrop(url: String?): CoverBackdrop? =
        if (url.isNullOrBlank()) null else synchronized(cache) { cache.get(url) }

    suspend fun get(context: Context, url: String?): ImageBitmap? = getBackdrop(context, url)?.bitmap

    suspend fun getBackdrop(context: Context, url: String?): CoverBackdrop? {
        if (url.isNullOrBlank()) return null
        peekBackdrop(url)?.let { return it }
        val mutex = synchronized(locks) { locks.getOrPut(url) { Mutex() } }
        return mutex.withLock {
            peekBackdrop(url)?.let { return@withLock it }
            val result = withContext(Dispatchers.Default) {
                runCatching {
                    val request = ImageRequest.Builder(context)
                        .data(url)
                        .size(SIZE, SIZE)
                        .scale(Scale.FILL)
                        .precision(Precision.INEXACT)
                        .allowHardware(false)
                        .bitmapConfig(Bitmap.Config.ARGB_8888)
                        .build()
                    val res = context.imageLoader.execute(request) as? SuccessResult ?: return@runCatching null
                    val src = res.drawable.toBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
                    val (primary, accent) = extractPalette(src)
                    val blurred = boxBlur(src.copy(Bitmap.Config.ARGB_8888, true))
                    CoverBackdrop(
                        bitmap = blurred.asImageBitmap(),
                        primaryColor = primary,
                        accentColor = accent,
                    )
                }.getOrNull()
            }
            if (result != null) synchronized(cache) { cache.put(url, result) }
            synchronized(locks) { locks.remove(url) }
            result
        }
    }

    /**
     * 基于 64×64 小图的 12 色相桶轻量主色采样（耗时 < 0.5ms）：
     * - 挑出高饱和度+高占比的主色与次要互补/邻近点缀色；
     * - 将亮度钳制在深邃流光区间，避免亮色封面把前景白色文字冲淡。
     */
    private fun extractPalette(bitmap: Bitmap): Pair<Color, Color> {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)

        val buckets = 12
        val weight = FloatArray(buckets)
        val sumR = FloatArray(buckets)
        val sumG = FloatArray(buckets)
        val sumB = FloatArray(buckets)
        var totalR = 0f; var totalG = 0f; var totalB = 0f; var totalN = 0f
        val hsv = FloatArray(3)

        var idx = 0
        while (idx < px.size) {
            val c = px[idx]
            idx += 2 // 隔点采样（~2048 点），极速且充分
            val a = (c ushr 24) and 0xFF
            if (a < 128) continue
            val r = (c ushr 16) and 0xFF
            val g = (c ushr 8) and 0xFF
            val b = c and 0xFF
            totalR += r; totalG += g; totalB += b; totalN += 1f

            AndroidColor.RGBToHSV(r, g, b, hsv)
            val sat = hsv[1]
            val value = hsv[2]
            if (value < 0.10f || value > 0.96f) continue
            val bIdx = ((hsv[0] / 360f) * buckets).toInt().coerceIn(0, buckets - 1)
            val score = (0.25f + sat * 1.8f) * (1f - kotlin.math.abs(value - 0.55f) * 0.6f)
            weight[bIdx] += score
            sumR[bIdx] += r * score
            sumG[bIdx] += g * score
            sumB[bIdx] += b * score
        }

        val ranked = (0 until buckets).filter { weight[it] > 0f }.sortedByDescending { weight[it] }
        fun bucketToColor(bIdx: Int, targetValMin: Float, targetValMax: Float, minSat: Float): Color {
            val wt = max(weight[bIdx], 1e-3f)
            val r = (sumR[bIdx] / wt).toInt().coerceIn(0, 255)
            val g = (sumG[bIdx] / wt).toInt().coerceIn(0, 255)
            val b = (sumB[bIdx] / wt).toInt().coerceIn(0, 255)
            AndroidColor.RGBToHSV(r, g, b, hsv)
            hsv[1] = hsv[1].coerceIn(minSat, 0.78f)
            hsv[2] = hsv[2].coerceIn(targetValMin, targetValMax)
            return Color(AndroidColor.HSVToColor(hsv))
        }

        if (ranked.isEmpty()) {
            if (totalN <= 0f) return Color(0xFF1A3A72) to Color(0xFF4F8DFF)
            AndroidColor.RGBToHSV(
                (totalR / totalN).toInt().coerceIn(0, 255),
                (totalG / totalN).toInt().coerceIn(0, 255),
                (totalB / totalN).toInt().coerceIn(0, 255),
                hsv,
            )
            hsv[1] = hsv[1].coerceIn(0.28f, 0.65f)
            hsv[2] = hsv[2].coerceIn(0.24f, 0.42f)
            val p = Color(AndroidColor.HSVToColor(hsv))
            hsv[2] = (hsv[2] + 0.16f).coerceAtMost(0.62f)
            return p to Color(AndroidColor.HSVToColor(hsv))
        }

        val primaryIdx = ranked.first()
        val accentIdx = ranked.drop(1).firstOrNull { candidate ->
            val diff = kotlin.math.abs(candidate - primaryIdx)
            val dist = kotlin.math.min(diff, buckets - diff)
            dist >= 2
        } ?: ranked.getOrElse(1) { primaryIdx }

        val primary = bucketToColor(primaryIdx, targetValMin = 0.24f, targetValMax = 0.46f, minSat = 0.32f)
        val accent = bucketToColor(accentIdx, targetValMin = 0.38f, targetValMax = 0.62f, minSat = 0.42f)
        return primary to accent
    }

    private fun boxBlur(bitmap: Bitmap): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val px = IntArray(w * h)
        bitmap.getPixels(px, 0, w, 0, 0, w, h)
        val tmp = IntArray(w * h)
        repeat(PASSES) {
            boxBlurPass(px, tmp, w, h, RADIUS, horizontal = true)
            boxBlurPass(tmp, px, w, h, RADIUS, horizontal = false)
        }
        bitmap.setPixels(px, 0, w, 0, 0, w, h)
        return bitmap
    }

    private fun boxBlurPass(src: IntArray, dst: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val outer = if (horizontal) h else w
        val inner = if (horizontal) w else h
        for (o in 0 until outer) {
            for (i in 0 until inner) {
                var a = 0; var rr = 0; var g = 0; var b = 0; var n = 0
                for (k in -r..r) {
                    val j = (i + k).coerceIn(0, inner - 1)
                    val c = if (horizontal) src[o * w + j] else src[j * w + o]
                    a += (c ushr 24) and 0xFF
                    rr += (c ushr 16) and 0xFF
                    g += (c ushr 8) and 0xFF
                    b += c and 0xFF
                    n++
                }
                val out = ((a / n) shl 24) or ((rr / n) shl 16) or ((g / n) shl 8) or (b / n)
                if (horizontal) dst[o * w + i] = out else dst[i * w + o] = out
            }
        }
    }
}
