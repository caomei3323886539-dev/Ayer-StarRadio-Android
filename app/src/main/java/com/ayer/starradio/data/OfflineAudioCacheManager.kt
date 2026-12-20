package com.ayer.starradio.data

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class OfflineCacheState(
    val cachedIds: Set<String> = emptySet(),
    val downloadingIds: Set<String> = emptySet(),
    val totalBytes: Long = 0L,
) {
    val cachedCount: Int get() = cachedIds.size
}

/**
 * 单曲离线音频缓存管理：
 * - 文件存放于 filesDir/audio_cache/<safe_track_id>.<ext>；
 * - 下载时写入 .part 临时文件，完成后原子重命名，杜绝半截损坏音频；
 * - 播放前自动检测命中缓存，命中直接返回 file:// URI 实现真正断网播放。
 */
class OfflineAudioCacheManager(
    context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .addInterceptor(StarRadioMirrorFailoverInterceptor())
        .build(),
) {
    companion object {
        const val CACHE_DIR_NAME = "audio_cache"

        fun safeTrackKey(trackId: String): String =
            trackId.trim().replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "track" }

        fun extensionFor(audioUrl: String, mime: String?): String {
            val cleanUrl = audioUrl.substringBefore('?').substringBefore('#')
            val urlExt = cleanUrl.substringAfterLast('.', "").lowercase()
            if (urlExt in setOf("mp3", "wav", "flac", "m4a", "ogg", "aac", "opus")) return urlExt
            return when (mime?.lowercase()) {
                "audio/wav", "audio/x-wav" -> "wav"
                "audio/flac" -> "flac"
                "audio/mp4", "audio/m4a", "audio/aac" -> "m4a"
                "audio/ogg" -> "ogg"
                else -> "mp3"
            }
        }

        fun targetFile(cacheDir: File, trackId: String, audioUrl: String, mime: String?): File =
            File(cacheDir, "${safeTrackKey(trackId)}.${extensionFor(audioUrl, mime)}")
    }

    private val cacheDir = File(context.filesDir, CACHE_DIR_NAME).apply { mkdirs() }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _state = MutableStateFlow(OfflineCacheState())
    val state: StateFlow<OfflineCacheState> = _state.asStateFlow()

    /** safeKey -> original trackId 映射，供扫描目录还原已缓存曲目列表 */
    private val keyToFile = HashMap<String, File>()

    init {
        refreshIndex()
    }

    fun refreshIndex() {
        val files = cacheDir.listFiles()?.filter { it.isFile && !it.name.endsWith(".part") && it.length() > 0L } ?: emptyList()
        val ids = HashSet<String>()
        var bytes = 0L
        synchronized(keyToFile) {
            keyToFile.clear()
            files.forEach { f ->
                val baseName = f.nameWithoutExtension
                keyToFile[baseName] = f
                ids.add(baseName)
                bytes += f.length()
            }
        }
        _state.update { it.copy(cachedIds = ids, totalBytes = bytes) }
    }

    fun isCached(trackId: String): Boolean {
        val key = safeTrackKey(trackId)
        return key in _state.value.cachedIds || getCachedFile(trackId) != null
    }

    fun getCachedFile(trackId: String): File? {
        val key = safeTrackKey(trackId)
        synchronized(keyToFile) {
            keyToFile[key]?.takeIf { it.exists() && it.length() > 0L }?.let { return it }
        }
        val found = cacheDir.listFiles()?.firstOrNull {
            it.isFile && !it.name.endsWith(".part") && it.nameWithoutExtension == key && it.length() > 0L
        }
        if (found != null) {
            synchronized(keyToFile) { keyToFile[key] = found }
        }
        return found
    }

    /** 播放前解析实际播放地址：本地音乐或命中离线缓存优先走本地 URI。 */
    fun resolvePlaybackUri(track: Track): String {
        if (track.audioUrl.startsWith("content://") || track.audioUrl.startsWith("file://")) {
            return track.audioUrl
        }
        val cached = getCachedFile(track.id)
        return if (cached != null) Uri.fromFile(cached).toString() else track.audioUrl
    }

    suspend fun download(track: Track): Result<File> = withContext(Dispatchers.IO) {
        if (track.audioUrl.startsWith("content://") || track.audioUrl.startsWith("file://")) {
            return@withContext Result.failure(IllegalArgumentException("本机音乐无需离线缓存"))
        }
        val key = safeTrackKey(track.id)
        getCachedFile(track.id)?.let { return@withContext Result.success(it) }
        if (key in _state.value.downloadingIds) {
            return@withContext Result.failure(IllegalStateException("正在下载中"))
        }

        _state.update { it.copy(downloadingIds = it.downloadingIds + key) }
        val target = targetFile(cacheDir, track.id, track.audioUrl, track.audioMime)
        val part = File(cacheDir, target.name + ".part")
        try {
            cacheDir.mkdirs()
            val req = Request.Builder().url(track.audioUrl).build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("音频响应为空")
                body.byteStream().use { input ->
                    FileOutputStream(part).use { out ->
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                        }
                        out.flush()
                    }
                }
            }
            if (part.length() <= 0L) error("下载文件为空")
            if (target.exists()) target.delete()
            if (!part.renameTo(target)) {
                part.copyTo(target, overwrite = true)
                part.delete()
            }
            refreshIndex()
            Result.success(target)
        } catch (t: Throwable) {
            runCatching { part.delete() }
            Result.failure(t)
        } finally {
            _state.update { it.copy(downloadingIds = it.downloadingIds - key) }
        }
    }

    fun delete(trackId: String): Boolean {
        val key = safeTrackKey(trackId)
        var deleted = false
        cacheDir.listFiles()?.forEach { f ->
            if (f.isFile && (f.nameWithoutExtension == key || f.name.startsWith("$key."))) {
                if (f.delete()) deleted = true
            }
        }
        refreshIndex()
        return deleted
    }

    fun clearAll(): Int {
        var count = 0
        cacheDir.listFiles()?.forEach { f ->
            if (f.isFile && f.delete()) count++
        }
        refreshIndex()
        return count
    }

    fun downloadAsync(track: Track, onDone: (Result<File>) -> Unit = {}) {
        scope.launch {
            val res = download(track)
            onDone(res)
        }
    }
}
