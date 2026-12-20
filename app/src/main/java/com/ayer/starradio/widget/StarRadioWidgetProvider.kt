package com.ayer.starradio.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Build
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import coil.size.Scale
import com.ayer.starradio.MainActivity
import com.ayer.starradio.R
import com.ayer.starradio.data.ThemeSkin
import com.ayer.starradio.playback.StarRadioPlaybackService
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 原生轻量桌面播放小组件（AppWidgetProvider + RemoteViews）：
 * - 兼容 Android 8–15，支持 4×1 / 4×2 缩放；
 * - 展示当前曲目封面缩略图、歌名、歌手与上一首 / 播放暂停 / 下一首控制；
 * - 点击主体打开星音电台，控制按钮通过广播联动 [StarRadioPlaybackService]。
 */
class StarRadioWidgetProvider : AppWidgetProvider() {

    companion object {
        const val ACTION_TOGGLE_PLAY = "com.ayer.starradio.widget.ACTION_TOGGLE_PLAY"
        const val ACTION_NEXT = "com.ayer.starradio.widget.ACTION_NEXT"
        const val ACTION_PREV = "com.ayer.starradio.widget.ACTION_PREV"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        @Volatile private var lastTitle: String = "星音电台"
        @Volatile private var lastArtist: String = "星界回响 · 艾耶尔大陆电台"
        @Volatile private var lastCoverUrl: String? = null
        @Volatile private var lastPlaying: Boolean = false
        @Volatile private var cachedCoverUrl: String? = null
        @Volatile private var cachedCoverBitmap: Bitmap? = null
        /** 当前主题皮肤（null 表示尚未读取 DataStore） */
        @Volatile private var currentSkin: ThemeSkin? = null

        const val ACTION_THEME_CHANGED = "com.ayer.starradio.widget.ACTION_THEME_CHANGED"

        private suspend fun resolveSkin(context: Context): ThemeSkin {
            currentSkin?.let { return it }
            val skin = runCatching {
                (context.applicationContext as? com.ayer.starradio.StarRadioApplication)
                    ?.preferencesRepository?.preferences?.first()?.themeSkin
            }.getOrNull() ?: ThemeSkin.DEFAULT
            currentSkin = skin
            return skin
        }

        /** 主题切换时立即刷新桌面小组件配色。 */
        fun onThemeChanged(context: Context, skin: ThemeSkin) {
            currentSkin = skin
            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, StarRadioWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val bmp = if (lastCoverUrl != null && lastCoverUrl == cachedCoverUrl) cachedCoverBitmap else null
            pushViews(appContext, manager, ids, bmp, skin)
        }

        fun updateAll(
            context: Context,
            title: String?,
            artist: String?,
            coverUrl: String?,
            isPlaying: Boolean,
        ) {
            lastTitle = title?.takeIf { it.isNotBlank() } ?: "星音电台"
            lastArtist = artist?.takeIf { it.isNotBlank() } ?: "星界回响 · 艾耶尔大陆电台"
            lastCoverUrl = coverUrl
            lastPlaying = isPlaying

            val appContext = context.applicationContext
            val manager = AppWidgetManager.getInstance(appContext)
            val ids = manager.getAppWidgetIds(ComponentName(appContext, StarRadioWidgetProvider::class.java))
            if (ids.isEmpty()) return

            val bitmapNow = if (coverUrl != null && coverUrl == cachedCoverUrl) cachedCoverBitmap else null
            scope.launch {
                val skin = resolveSkin(appContext)
                pushViews(appContext, manager, ids, bitmapNow, skin)
            }

            if (!coverUrl.isNullOrBlank() && coverUrl != cachedCoverUrl) {
                scope.launch {
                    val bmp = loadRoundedCover(appContext, coverUrl)
                    cachedCoverUrl = coverUrl
                    cachedCoverBitmap = bmp
                    if (coverUrl == lastCoverUrl) {
                        val currentIds = manager.getAppWidgetIds(ComponentName(appContext, StarRadioWidgetProvider::class.java))
                        if (currentIds.isNotEmpty()) pushViews(appContext, manager, currentIds, bmp, resolveSkin(appContext))
                    }
                }
            }
        }

        private fun pushViews(
            context: Context,
            manager: AppWidgetManager,
            widgetIds: IntArray,
            coverBitmap: Bitmap?,
            skin: ThemeSkin = currentSkin ?: ThemeSkin.DEFAULT,
    ) {
            val sletia = skin == ThemeSkin.SLETIA
        val views = RemoteViews(context.packageName, R.layout.widget_star_radio).apply {
                setInt(R.id.widget_root, "setBackgroundResource", if (sletia) R.drawable.widget_bg_sletia else R.drawable.widget_bg)
                setInt(R.id.widget_btn_play, "setBackgroundResource", if (sletia) R.drawable.widget_play_btn_bg_sletia else R.drawable.widget_play_btn_bg)
                setTextViewText(R.id.widget_title, lastTitle)
                setTextViewText(R.id.widget_artist, lastArtist)
                setImageViewResource(
                    R.id.widget_btn_play,
                    if (lastPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
                )
                if (coverBitmap != null) {
                    setImageViewBitmap(R.id.widget_cover, coverBitmap)
                } else {
                    setImageViewResource(R.id.widget_cover, R.drawable.icon_preview_default)
                }

                val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
                    ?: Intent(context, MainActivity::class.java)
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                val openPi = PendingIntent.getActivity(
                    context,
                    0,
                    launchIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                setOnClickPendingIntent(R.id.widget_root, openPi)
                setOnClickPendingIntent(R.id.widget_btn_prev, actionPendingIntent(context, ACTION_PREV, 1))
                setOnClickPendingIntent(R.id.widget_btn_play, actionPendingIntent(context, ACTION_TOGGLE_PLAY, 2))
                setOnClickPendingIntent(R.id.widget_btn_next, actionPendingIntent(context, ACTION_NEXT, 3))
            }
            for (id in widgetIds) {
                manager.updateAppWidget(id, views)
            }
        }

        private fun actionPendingIntent(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, StarRadioWidgetProvider::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private suspend fun loadRoundedCover(context: Context, url: String): Bitmap? = runCatching {
            val req = ImageRequest.Builder(context)
                .data(url)
                .size(144, 144)
                .scale(Scale.FILL)
                .allowHardware(false)
                .bitmapConfig(Bitmap.Config.ARGB_8888)
                .build()
            val result = context.imageLoader.execute(req) as? SuccessResult ?: return@runCatching null
            val raw = result.drawable.toBitmap(144, 144, Bitmap.Config.ARGB_8888)
            roundBitmap(raw, 24f)
        }.getOrNull()

        private fun roundBitmap(src: Bitmap, radiusPx: Float): Bitmap {
            val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(RectF(0f, 0f, src.width.toFloat(), src.height.toFloat()), radiusPx, radiusPx, paint)
            return out
        }
    }

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val bmp = if (lastCoverUrl != null && lastCoverUrl == cachedCoverUrl) cachedCoverBitmap else null
        val appContext = context.applicationContext
        // 进程被重建后 onUpdate 可能先于任何播放事件到达，此时异步读取 DataStore 主题
        scope.launch {
            val skin = resolveSkin(appContext)
            pushViews(appContext, appWidgetManager, appWidgetIds, bmp, skin)
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action ?: return
        if (action == ACTION_TOGGLE_PLAY || action == ACTION_NEXT || action == ACTION_PREV) {
            val serviceIntent = Intent(context, StarRadioPlaybackService::class.java).setAction(action)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            }.onFailure {
                // 若后台启动服务受限，则唤醒主界面并交由用户继续控制
                val launch = context.packageManager.getLaunchIntentForPackage(context.packageName)
                launch?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (launch != null) runCatching { context.startActivity(launch) }
            }
        }
    }
}
