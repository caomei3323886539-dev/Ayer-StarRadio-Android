package com.ayer.starradio.playback

import android.content.Context
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.CacheDataSink
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.upstream.DefaultLoadErrorHandlingPolicy
import com.ayer.starradio.data.StarRadioMirrorFailoverInterceptor
import com.ayer.starradio.data.StarRadioMirrorRouter
import okhttp3.OkHttpClient
import okhttp3.Protocol
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * 应用级唯一 [SimpleCache]。同一目录上重复构造 SimpleCache 会触发文件锁冲突，
 * 因此进程内只允许这一处实例。
 *
 * 数据源链路：OkHttp → CacheDataSource → DefaultDataSource。
 * [DefaultDataSource] 让 `file://` / `content://`（离线缓存与本机音乐）直接本地读取，
 * 不会把本地文件再写入流式缓存。
 */
@UnstableApi
object StarRadioPlaybackCache {

    @Volatile
    private var simpleCache: SimpleCache? = null
    private val lock = Any()

    fun cache(context: Context): SimpleCache {
        simpleCache?.let { return it }
        synchronized(lock) {
            simpleCache?.let { return it }
            val app = context.applicationContext
            val created = SimpleCache(
                File(app.cacheDir, PlaybackStreamingConfig.CACHE_DIR_NAME),
                LeastRecentlyUsedCacheEvictor(PlaybackStreamingConfig.CACHE_MAX_BYTES),
                StandaloneDatabaseProvider(app),
            )
            simpleCache = created
            return created
        }
    }

    fun dataSourceFactory(context: Context): DataSource.Factory {
        val app = context.applicationContext
        val cache = cache(app)
        val okHttpClient = OkHttpClient.Builder()
            .protocols(listOf(Protocol.HTTP_2, Protocol.HTTP_1_1))
            .connectTimeout(PlaybackStreamingConfig.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(PlaybackStreamingConfig.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .retryOnConnectionFailure(PlaybackStreamingConfig.RETRY_ON_CONNECTION_FAILURE)
            .addInterceptor(StarRadioMirrorFailoverInterceptor())
            .build()
        val httpFactory = OkHttpDataSource.Factory(okHttpClient)
            .setUserAgent("Ayer-StarRadio-Android")
        val cacheDataSourceFactory = CacheDataSource.Factory()
            .setCache(cache)
            .setUpstreamDataSourceFactory(httpFactory)
            .setCacheWriteDataSinkFactory(CacheDataSink.Factory().setCache(cache))
            .setCacheKeyFactory { dataSpec ->
                StarRadioMirrorRouter.cacheKeyForUrl(dataSpec.uri.toString(), dataSpec.key)
            }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
        return DefaultDataSource.Factory(app, cacheDataSourceFactory)
    }

    fun loadControl(): DefaultLoadControl =
        DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                PlaybackStreamingConfig.MIN_BUFFER_MS,
                PlaybackStreamingConfig.MAX_BUFFER_MS,
                PlaybackStreamingConfig.BUFFER_FOR_PLAYBACK_MS,
                PlaybackStreamingConfig.BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS,
            )
            .setPrioritizeTimeOverSizeThresholds(
                PlaybackStreamingConfig.PRIORITIZE_TIME_OVER_SIZE_THRESHOLDS,
            )
            .build()

    fun loadErrorHandlingPolicy(): DefaultLoadErrorHandlingPolicy =
        DefaultLoadErrorHandlingPolicy(PlaybackStreamingConfig.MIN_LOADABLE_RETRY_COUNT)
}
