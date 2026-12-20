package com.ayer.starradio.ui.components

import android.content.Context
import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import android.util.LruCache
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Precision
import coil.size.Scale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 正在播放页的氛围背景缓存：把封面缩到 64×64，在 CPU 上做一次快速盒式模糊并缓存为 ImageBitmap。
 * 播放页展开/收起动画期间只需把这张小图拉伸绘制，完全不做逐帧 GPU 模糊（RenderEffect），
 * 因此不会出现背景“弹出”。当前曲目变化时会提前预热。
 */
object BlurredBackdropCache {
    private const val SIZE = 64
    private const val RADIUS = 7
    private const val PASSES = 3

    private val cache = LruCache<String, ImageBitmap>(16)
    private val locks = HashMap<String, Mutex>()

    /** 已缓存则立即返回，否则返回 null（不触发加载）。 */
    fun peek(url: String?): ImageBitmap? = if (url.isNullOrBlank()) null else synchronized(cache) { cache.get(url) }

    /** 返回缓存的模糊封面；未命中时在后台加载、缩小并模糊。失败返回 null。 */
    suspend fun get(context: Context, url: String?): ImageBitmap? {
        if (url.isNullOrBlank()) return null
        peek(url)?.let { return it }
        val mutex = synchronized(locks) { locks.getOrPut(url) { Mutex() } }
        return mutex.withLock {
            peek(url)?.let { return@withLock it }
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
                    val blurred = boxBlur(src.copy(Bitmap.Config.ARGB_8888, true))
                    blurred.asImageBitmap()
                }.getOrNull()
            }
            if (result != null) synchronized(cache) { cache.put(url, result) }
            synchronized(locks) { locks.remove(url) }
            result
        }
    }

    /** 多趟盒式模糊（近似高斯），在 64×64 上耗时远小于 1ms。 */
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
