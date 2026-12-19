package com.ayer.starradio

import android.app.Application
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.ayer.starradio.data.CatalogRepository
import com.ayer.starradio.data.UserPreferencesRepository
import com.ayer.starradio.icon.AppIconManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class StarRadioApplication : Application(), ImageLoaderFactory {

    lateinit var catalogRepository: CatalogRepository
        private set
    lateinit var preferencesRepository: UserPreferencesRepository
        private set

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        catalogRepository = CatalogRepository(this)
        preferencesRepository = UserPreferencesRepository(this)
        // 启动时校正桌面图标与保存的偏好一致
        appScope.launch {
            val prefs = preferencesRepository.preferences.first()
            val target = if (prefs.syncLauncherIcon) prefs.themeSkin else prefs.launcherIconSkin
            AppIconManager.applyIcon(this@StarRadioApplication, target)
        }
    }

    override fun newImageLoader(): ImageLoader = ImageLoader.Builder(this)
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
