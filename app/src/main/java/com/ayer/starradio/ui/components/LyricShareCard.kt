package com.ayer.starradio.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.ayer.starradio.data.LyricLine
import com.ayer.starradio.data.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

/** 歌词分享卡片的纯文本格式化与选择规则（可单元测试）。 */
object LyricShareFormatter {
    const val MAX_SELECTED_LINES = 4
    const val BRAND_FOOTER = "星音电台 · Ayer StarRadio"

    /** 切换某一行的选中状态：最多 4 句；返回按歌词顺序排列的新选择。 */
    fun toggleSelection(selected: Set<Int>, index: Int, lineCount: Int): Set<Int> {
        if (index !in 0 until lineCount) return selected
        return when {
            index in selected -> (selected - index).toSortedSet()
            selected.size >= MAX_SELECTED_LINES -> selected
            else -> (selected + index).toSortedSet()
        }
    }

    /** 默认选择：从当前播放行开始，向后取最多 [count] 句非空歌词。 */
    fun defaultSelection(lines: List<LyricLine>, currentIndex: Int, count: Int = 2): Set<Int> {
        if (lines.isEmpty()) return emptySet()
        val start = currentIndex.coerceIn(0, lines.lastIndex)
        val result = sortedSetOf<Int>()
        var i = start
        while (i < lines.size && result.size < count.coerceIn(1, MAX_SELECTED_LINES)) {
            if (lines[i].text.isNotBlank() || !lines[i].translation.isNullOrBlank()) result += i
            i++
        }
        if (result.isEmpty()) result += start
        return result
    }

    fun selectedLines(lines: List<LyricLine>, selected: Set<Int>): List<LyricLine> =
        selected.sorted().mapNotNull { lines.getOrNull(it) }

    /** 复制用的双语歌词文本。 */
    fun formatShareText(track: Track, lines: List<LyricLine>): String {
        val sb = StringBuilder()
        lines.forEach { line ->
            if (line.text.isNotBlank()) sb.append(line.text.trim()).append('\n')
            line.translation?.trim()?.takeIf { it.isNotEmpty() && it != line.text.trim() }?.let {
                sb.append(it).append('\n')
            }
        }
        sb.append('\n').append("—— ").append(track.title)
        if (track.artist.isNotBlank()) sb.append(" · ").append(track.artist)
        sb.append('\n').append(BRAND_FOOTER)
        return sb.toString()
    }
}

/** 离屏绘制 1080px 宽的歌词分享卡片。 */
object LyricShareCardRenderer {
    const val CARD_WIDTH = 1080

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(shift: Int) = ((a shr shift and 0xFF) * (1f - t) + (b shr shift and 0xFF) * t).toInt().coerceIn(0, 255)
        return Color.argb(255, ch(16), ch(8), ch(0))
    }

    private fun layout(text: String, paint: TextPaint, width: Int, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL): StaticLayout =
        StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(align)
            .setLineSpacing(0f, 1.12f)
            .setIncludePad(false)
            .build()

    private fun roundedCover(src: Bitmap, size: Int, radius: Float): Bitmap {
        val scaled = Bitmap.createScaledBitmap(src, size, size, true)
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = BitmapShader(scaled, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        }
        canvas.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, paint)
        return out
    }

    /**
     * @param primary 封面主色 / 主题色
     * @param accent 点缀色
     */
    fun render(
        track: Track,
        lines: List<LyricLine>,
        cover: Bitmap?,
        primary: Int,
        accent: Int,
    ): Bitmap {
        val w = CARD_WIDTH
        val pad = 84f
        val contentW = (w - pad * 2).toInt()

        val titlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 58f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val artistPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(200, 255, 255, 255)
            textSize = 38f
        }
        val lyricPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 56f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val transPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = blend(accent, Color.WHITE, 0.55f)
            textSize = 42f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        }
        val footerPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(215, 255, 255, 255)
            textSize = 34f
            letterSpacing = 0.08f
        }

        val titleLayout = layout(track.title, titlePaint, contentW - 300)
        val artistLayout = layout(track.artist, artistPaint, contentW - 300)
        val coverSize = 240

        data class Block(val main: StaticLayout?, val trans: StaticLayout?)
        val blocks = lines.map { line ->
            Block(
                main = line.text.trim().takeIf { it.isNotEmpty() }?.let { layout(it, lyricPaint, contentW - 40) },
                trans = line.translation?.trim()?.takeIf { it.isNotEmpty() }?.let { layout(it, transPaint, contentW - 40) },
            )
        }

        val headerTop = 96f
        val headerH = maxOf(coverSize.toFloat(), (titleLayout.height + artistLayout.height + 18).toFloat())
        var lyricsH = 0f
        blocks.forEach { b ->
            lyricsH += (b.main?.height ?: 0) + (if (b.main != null && b.trans != null) 14 else 0) + (b.trans?.height ?: 0) + 52f
        }
        val lyricsTop = headerTop + headerH + 96f
        val footerTop = lyricsTop + lyricsH + 40f
        val height = (footerTop + 120f).toInt().coerceAtLeast(1350)

        val bmp = Bitmap.createBitmap(w, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // 渐变底：主题/封面主色 → 深色
        val top = blend(primary, Color.WHITE, 0.08f)
        val mid = blend(primary, Color.BLACK, 0.35f)
        val bottom = blend(primary, Color.BLACK, 0.72f)
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, w.toFloat(), height.toFloat(), intArrayOf(top, mid, bottom), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), height.toFloat(), bgPaint)
        // 柔光点缀
        val glow = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.RadialGradient(w * 0.85f, 120f, 620f, blend(accent, Color.WHITE, 0.25f) and 0x00FFFFFF or 0x66000000, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), height.toFloat(), glow)
        // 细边框
        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 3f
            color = Color.argb(70, 255, 255, 255)
        }
        canvas.drawRoundRect(RectF(28f, 28f, w - 28f, height - 28f), 56f, 56f, border)

        // 封面
        if (cover != null) {
            val rc = roundedCover(cover, coverSize, 44f)
            canvas.drawBitmap(rc, pad, headerTop, null)
        } else {
            val ph = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 255, 255, 255) }
            canvas.drawRoundRect(RectF(pad, headerTop, pad + coverSize, headerTop + coverSize), 44f, 44f, ph)
        }
        val textLeft = pad + coverSize + 56f
        val textBlockH = titleLayout.height + 18 + artistLayout.height
        var ty = headerTop + (headerH - textBlockH) / 2f
        canvas.save(); canvas.translate(textLeft, ty); titleLayout.draw(canvas); canvas.restore()
        ty += titleLayout.height + 18
        canvas.save(); canvas.translate(textLeft, ty); artistLayout.draw(canvas); canvas.restore()

        // 分隔线
        val divider = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 2f
            shader = LinearGradient(pad, 0f, w - pad, 0f, Color.argb(0, 255, 255, 255), Color.argb(120, 255, 255, 255), Shader.TileMode.CLAMP)
        }
        val divY = headerTop + headerH + 48f
        canvas.drawLine(pad, divY, w - pad, divY, divider)

        // 歌词：左侧高亮竖条
        var y = lyricsTop
        val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blend(accent, Color.WHITE, 0.35f) }
        blocks.forEach { b ->
            val blockH = (b.main?.height ?: 0) + (if (b.main != null && b.trans != null) 14 else 0) + (b.trans?.height ?: 0)
            canvas.drawRoundRect(RectF(pad, y + 6f, pad + 10f, y + blockH - 6f), 5f, 5f, barPaint)
            var ly = y
            b.main?.let {
                canvas.save(); canvas.translate(pad + 40f, ly); it.draw(canvas); canvas.restore()
                ly += it.height + (if (b.trans != null) 14 else 0)
            }
            b.trans?.let {
                canvas.save(); canvas.translate(pad + 40f, ly); it.draw(canvas); canvas.restore()
            }
            y += blockH + 52f
        }

        // 底部角标
        val footerY = height - 96f
        canvas.drawLine(pad, footerY - 36f, w - pad, footerY - 36f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeWidth = 1.5f; color = Color.argb(60, 255, 255, 255)
        })
        val star = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = blend(accent, Color.WHITE, 0.4f) }
        canvas.drawCircle(pad + 12f, footerY + 16f, 9f, star)
        canvas.drawText(LyricShareFormatter.BRAND_FOOTER, pad + 40f, footerY + 28f, footerPaint)
        val right = TextPaint(footerPaint).apply { textAlign = Paint.Align.RIGHT; textSize = 30f }
        canvas.drawText("Ayer StarRadio", w - pad, footerY + 28f, right)
        return bmp
    }

    suspend fun loadCover(context: Context, url: String?): Bitmap? {
        if (url.isNullOrBlank()) return null
        return withContext(Dispatchers.IO) {
            runCatching {
                val req = ImageRequest.Builder(context).data(url).size(480, 480).allowHardware(false)
                    .bitmapConfig(Bitmap.Config.ARGB_8888).build()
                val res = context.imageLoader.execute(req) as? SuccessResult ?: return@runCatching null
                res.drawable.toBitmap(480, 480, Bitmap.Config.ARGB_8888)
            }.getOrNull()
        }
    }

    /** 写入 cacheDir/shared_cards/ 并返回文件。 */
    suspend fun saveToCache(context: Context, bitmap: Bitmap): File = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared_cards").apply { mkdirs() }
        // 清理 1 天前的旧卡片
        val cutoff = System.currentTimeMillis() - 24 * 3600_000L
        dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { runCatching { it.delete() } }
        val file = File(dir, "lyric_card_" + System.currentTimeMillis() + ".png")
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        file
    }

    fun shareImage(context: Context, file: File, text: String) {
        val uri = FileProvider.getUriForFile(context, context.packageName + ".fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_TEXT, text)
            clipData = ClipData.newUri(context.contentResolver, "lyric_card", uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "分享歌词卡片").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    fun copyText(context: Context, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("星音电台歌词", text))
    }
}
