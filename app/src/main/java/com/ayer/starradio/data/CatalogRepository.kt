package com.ayer.starradio.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.decodeFromJsonElement
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

data class CatalogState(
    val catalog: Catalog? = null,
    val isRefreshing: Boolean = false,
    /** 当前展示的数据是否来自本地缓存 */
    val fromCache: Boolean = false,
    /** 最近一次成功从线上同步的时间（本地毫秒） */
    val lastSyncMs: Long? = null,
    val error: String? = null,
) {
    val tracks: List<Track> get() = catalog?.tracks.orEmpty()
}

class CatalogRepository(private val context: Context) {

    companion object {
        /** 官方 GitHub Pages 源。曲库目录同步把它作为实时线路之一，媒体文件仍把它当作 CDN 兜底。 */
        const val SITE_BASE = StarRadioMirrorRouter.OFFICIAL_BASE
        const val CATALOG_RELATIVE_PATH = StarRadioMirrorRouter.CATALOG_RELATIVE_PATH
        val CATALOG_URL: String get() = StarRadioMirrorRouter.catalogRequestUrl()
        private const val TAG = "CatalogRepository"
        private const val CACHE_FILE = "tracks_cache.json"
        private const val CACHE_META = "tracks_cache_meta.txt"
        private const val LYRICS_DIR = "lyrics_cache"
    }

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .addInterceptor(StarRadioMirrorFailoverInterceptor())
        .build()

    private val _state = MutableStateFlow(CatalogState())
    val state: StateFlow<CatalogState> = _state.asStateFlow()

    private val refreshMutex = Mutex()
    private val lyricsMemory = HashMap<String, List<LyricLine>>()

    private val cacheFile get() = File(context.filesDir, CACHE_FILE)
    private val metaFile get() = File(context.filesDir, CACHE_META)

    /** 启动时：先读本地缓存立即展示，再静默联网刷新。 */
    suspend fun loadCachedThenRefresh() {
        withContext(Dispatchers.IO) {
            val cached = runCatching { if (cacheFile.exists()) cacheFile.readText() else null }.getOrNull()
            val lastSync = runCatching { if (metaFile.exists()) metaFile.readText().trim().toLongOrNull() else null }.getOrNull()
            if (!cached.isNullOrBlank()) {
                val parsed = runCatching { parseCatalog(cached) }.getOrNull()
                if (parsed != null) {
                    _state.value = _state.value.copy(catalog = parsed, fromCache = true, lastSyncMs = lastSync)
                }
            }
        }
        refresh()
    }

    /** 联网拉取最新 tracks.json；失败时保留缓存数据并记录错误。 */
    suspend fun refresh(): CatalogRefreshResult = refreshMutex.withLock {
        val previous = _state.value.catalog
        _state.value = _state.value.copy(isRefreshing = true)
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val body = httpGet(StarRadioMirrorRouter.catalogRequestUrl())
                val parsed = parseCatalog(body)
                require(parsed.tracks.isNotEmpty() || _state.value.tracks.isEmpty()) { "线上曲库为空" }
                if (CatalogFreshness.isRemoteOlder(previous, parsed)) {
                    error("线上曲库仍是旧缓存（${parsed.tracks.size} 首），已保留本地较新的 ${previous?.tracks?.size ?: 0} 首")
                }
                val now = System.currentTimeMillis()
                runCatching {
                    val tmp = File(context.filesDir, "$CACHE_FILE.tmp")
                    tmp.writeText(body)
                    if (!tmp.renameTo(cacheFile)) { cacheFile.writeText(body); tmp.delete() }
                    metaFile.writeText(now.toString())
                }
                parsed to now
            }
        }
        result.fold(
            onSuccess = { (parsed, now) ->
                val outcome = CatalogFreshness.successResult(previous, parsed)
                _state.value = CatalogState(catalog = parsed, isRefreshing = false, fromCache = false, lastSyncMs = now, error = null)
                outcome
            },
            onFailure = { e ->
                Log.w(TAG, "refresh failed", e)
                val reason = e.message ?: "同步失败"
                _state.value = _state.value.copy(isRefreshing = false, error = reason)
                CatalogRefreshResult.Failed(reason)
            },
        )
    }

    /** 获取某首歌的同步歌词（内联 LRC 直接解析；URL 形式则下载并缓存）。 */
    suspend fun loadLyrics(track: Track): List<LyricLine> = withContext(Dispatchers.IO) {
        lyricsMemory[track.id]?.let { return@withContext it }
        val lines = when (val src = track.lyrics) {
            LyricsSource.None -> emptyList()
            is LyricsSource.Inline -> LrcParser.parse(src.lrc)
            is LyricsSource.Remote -> {
                val file = File(File(context.filesDir, LYRICS_DIR).apply { mkdirs() }, safeName(track.id) + ".lrc")
                val text = runCatching { httpGet(src.url).also { runCatching { file.writeText(it) } } }
                    .getOrElse { runCatching { if (file.exists()) file.readText() else null }.getOrNull() }
                LrcParser.parse(text)
            }
        }
        val corrected = LyricTimingCorrection.correct(track.id, lines)
        if (corrected.isNotEmpty()) lyricsMemory[track.id] = corrected
        corrected
    }

    fun cacheSizeBytes(): Long {
        fun size(f: File): Long = if (f.isDirectory) f.listFiles()?.sumOf { size(it) } ?: 0L else if (f.exists()) f.length() else 0L
        return runCatching { size(cacheFile) + size(File(context.filesDir, LYRICS_DIR)) }.getOrDefault(0L)
    }

    private fun httpGet(url: String): String {
        val catalogRequest = StarRadioMirrorRouter.isCatalogUrl(url) ||
            url.contains(CATALOG_RELATIVE_PATH)
        val requestUrl = if (catalogRequest && !url.contains("${StarRadioMirrorRouter.CATALOG_CACHE_BUST_PARAM}=")) {
            StarRadioMirrorRouter.catalogRequestUrl()
        } else {
            url
        }
        val builder = Request.Builder()
            .url(requestUrl)
            .header("Cache-Control", "no-cache")
        if (catalogRequest) builder.header("Pragma", "no-cache")
        client.newCall(builder.build()).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            return resp.body?.string() ?: error("空响应")
        }
    }

    private fun safeName(s: String) = s.replace(Regex("[^A-Za-z0-9._-]"), "_")

    /** 解析 tracks.json。对字段缺失、类型变化保持宽容，单条坏数据不会导致整体失败。 */
    fun parseCatalog(raw: String): Catalog {
        val root = json.parseToJsonElement(raw.removePrefix("\uFEFF"))
        val (meta, array) = when (root) {
            is JsonArray -> null to root
            is JsonObject -> root to ((root["tracks"] ?: root["data"] ?: root["items"]) as? JsonArray ?: JsonArray(emptyList()))
            else -> error("无法识别的曲库格式")
        }
        val tracks = array.mapNotNull { el ->
            val dto = runCatching { json.decodeFromJsonElement<TrackDto>(el) }.getOrNull() ?: return@mapNotNull null
            runCatching { dto.toTrack() }.getOrNull()
        }.distinctBy { it.id }
            .filter { it.audioUrl.isNotBlank() }
        return Catalog(
            schemaVersion = (meta?.get("schema_version") as? JsonPrimitive)?.contentOrNull?.toIntOrNull(),
            generatedAt = (meta?.get("generated_at") as? JsonPrimitive)?.contentOrNull,
            tracks = tracks,
        )
    }

    private fun TrackDto.toTrack(): Track? {
        if (published == false) return null
        val audioPath = audio.assetPath() ?: audioUrl ?: return null
        val id = trackId ?: id ?: audioPath
        val coverPath = cover.assetPath() ?: coverUrl
        return Track(
            id = id,
            title = title?.takeIf { it.isNotBlank() } ?: "未命名曲目",
            artist = artist?.takeIf { it.isNotBlank() } ?: "艾耶尔大陆",
            album = album.orEmpty(),
            audioUrl = resolveUrl(audioPath),
            coverUrl = coverPath?.let { resolveUrl(it) },
            lyrics = resolveLyrics(lyrics, lyricsUrl ?: lrcUrl),
            publishedAt = publishedAt,
            updatedAt = updatedAt,
            audioBytes = audio.assetLong("bytes"),
            audioMime = audio.assetString("mime"),
        )
    }

    private fun resolveLyrics(el: JsonElement?, explicitUrl: String?): LyricsSource {
        if (!explicitUrl.isNullOrBlank()) return LyricsSource.Remote(resolveUrl(explicitUrl))
        return when (el) {
            null -> LyricsSource.None
            is JsonPrimitive -> {
                val s = el.contentOrNull?.trim().orEmpty()
                when {
                    s.isEmpty() -> LyricsSource.None
                    LrcParser.looksLikeLrc(s) || s.contains('\n') -> LyricsSource.Inline(s)
                    s.startsWith("http", true) || s.endsWith(".lrc", true) || s.endsWith(".txt", true) -> LyricsSource.Remote(resolveUrl(s))
                    else -> LyricsSource.Inline(s)
                }
            }
            is JsonObject -> {
                val url = listOf("url", "path", "lrc_url", "src").firstNotNullOfOrNull { k -> (el[k] as? JsonPrimitive)?.contentOrNull }
                val content = listOf("lrc", "content", "text", "synced").firstNotNullOfOrNull { k -> (el[k] as? JsonPrimitive)?.contentOrNull }
                when {
                    !content.isNullOrBlank() -> LyricsSource.Inline(content)
                    !url.isNullOrBlank() -> LyricsSource.Remote(resolveUrl(url))
                    else -> LyricsSource.None
                }
            }
            is JsonArray -> {
                // 数组形式：字符串行或以 time/text 为键的对象，统一转成内联 LRC
                val sb = StringBuilder()
                el.forEach { item ->
                    when (item) {
                        is JsonPrimitive -> item.contentOrNull?.let { sb.append(it).append('\n') }
                        is JsonObject -> {
                            val t = listOf("time", "time_ms", "start").firstNotNullOfOrNull { k -> (item[k] as? JsonPrimitive)?.contentOrNull }
                            val text = listOf("text", "line", "lyric").firstNotNullOfOrNull { k -> (item[k] as? JsonPrimitive)?.contentOrNull }
                            if (text != null) {
                                val ms = t?.toDoubleOrNull()?.let { if (it > 10_000) it.toLong() else (it * 1000).toLong() }
                                if (ms != null) sb.append(formatLrcTime(ms))
                                sb.append(text).append('\n')
                            }
                        }
                        else -> Unit
                    }
                }
                if (sb.isBlank()) LyricsSource.None else LyricsSource.Inline(sb.toString())
            }
        }
    }

    private fun formatLrcTime(ms: Long): String {
        val m = ms / 60_000
        val s = (ms % 60_000) / 1000
        val cs = (ms % 1000) / 10
        return "[%02d:%02d.%02d]".format(m, s, cs)
    }
}

/** 将相对路径解析为当前最快可用 CDN 上的绝对 URL，并改写旧的 github.io 缓存地址。 */
fun resolveUrl(path: String): String = StarRadioMirrorRouter.resolve(path)

sealed class CatalogRefreshResult {
    data class Success(
        val trackCount: Int,
        val addedCount: Int,
        val unchanged: Boolean,
        val message: String,
    ) : CatalogRefreshResult()

    data class Failed(val reason: String) : CatalogRefreshResult()
}

/** 比较本地与线上曲库的新鲜度，并生成同步结果文案。 */
object CatalogFreshness {
    fun isRemoteOlder(local: Catalog?, remote: Catalog): Boolean {
        if (local == null || local.tracks.isEmpty()) return false
        val localAt = local.generatedAt?.trim().orEmpty()
        val remoteAt = remote.generatedAt?.trim().orEmpty()
        if (localAt.isNotEmpty() && remoteAt.isNotEmpty()) {
            val cmp = remoteAt.compareTo(localAt)
            if (cmp < 0) return true
            if (cmp > 0) return false
        }
        return remote.tracks.size < local.tracks.size
    }

    fun successResult(previous: Catalog?, remote: Catalog): CatalogRefreshResult.Success {
        val previousIds = previous?.tracks?.map { it.id }?.toSet().orEmpty()
        val remoteIds = remote.tracks.map { it.id }.toSet()
        val addedCount = if (previousIds.isEmpty()) 0 else (remoteIds - previousIds).size
        val unchanged = previous != null &&
            previous.generatedAt == remote.generatedAt &&
            previousIds == remoteIds
        val message = when {
            previous == null || previous.tracks.isEmpty() ->
                "曲库已同步（${remote.tracks.size} 首）"
            addedCount > 0 ->
                "曲库已同步，新增 $addedCount 首（共 ${remote.tracks.size} 首）"
            unchanged ->
                "曲库已是最新（${remote.tracks.size} 首）"
            remote.tracks.size != previous.tracks.size ->
                "曲库已同步（${remote.tracks.size} 首）"
            else ->
                "曲库已同步，内容已更新（${remote.tracks.size} 首）"
        }
        return CatalogRefreshResult.Success(
            trackCount = remote.tracks.size,
            addedCount = addedCount,
            unchanged = unchanged,
            message = message,
        )
    }
}
