package com.ayer.starradio

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.ayer.starradio.data.CatalogRepository
import com.ayer.starradio.data.StarRadioCoverCacheInterceptor
import com.ayer.starradio.data.StarRadioMirrorFailoverInterceptor
import com.ayer.starradio.data.ThemeSkin
import com.ayer.starradio.data.UserPreferencesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class StarRadioApplication : Application(), ImageLoaderFactory {

    lateinit var catalogRepository: CatalogRepository
        private set
    lateinit var preferencesRepository: UserPreferencesRepository
        private set

    /**
     * 期望的桌面图标皮肤（与 DataStore 保持同步），供 MainActivity.onStop() 在退到后台时安全应用，
     * 避免前台调用 setComponentEnabledSetting 导致系统杀进程退出。
     */
    @Volatile
    var desiredLauncherIcon: ThemeSkin? = null

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        catalogRepository = CatalogRepository(this)
        preferencesRepository = UserPreferencesRepository(this)
        appScope.launch {
            preferencesRepository.preferences.collect { prefs ->
                desiredLauncherIcon = if (prefs.syncLauncherIcon) prefs.themeSkin else prefs.launcherIconSkin
            }
        }
    }

    override fun newImageLoader(): ImageLoader {
        // 封面（播放页 / 资料库 / 设置页迷你播放条）共用带故障转移的 OkHttp，
        // 连接 8s、读取 15s，失败后立刻切到下一条国内可用 CDN。
        val coverClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(StarRadioMirrorFailoverInterceptor())
            .build()
        return ImageLoader.Builder(this)
            .okHttpClient(coverClient)
            .components { add(StarRadioCoverCacheInterceptor()) }
            .memoryCache { MemoryCache.Builder(this).maxSizePercent(0.25).build() }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("cover_cache"))
                    .maxSizeBytes(256L * 1024 * 1024)
                    .build()
            }
            .crossfade(true)
            .respectCacheHeaders(false)
            .build()
    }
}
