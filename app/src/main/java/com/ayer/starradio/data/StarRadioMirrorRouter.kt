package com.ayer.starradio.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/**
 * 国内网络访问静态曲库时的多线路路由。
 *
 * 音频 / 封面 / 歌词等媒体文件继续走高速 CDN：
 * Fastly / Gcore / jsDelivr 优先，gh-proxy / 官方 GitHub Pages 兜底。
 *
 * 曲库目录 `data/tracks.json` 体积很小，但必须尽快看到新歌，因此单独走
 * 低缓存实时源：gh-proxy → GitHub Pages → raw.githubusercontent.com，
 * 最后才降级到 jsDelivr。两条线路各自维护状态，互不锁定。
 */
object StarRadioMirrorRouter {

    const val FASTLY_BASE =
        "https://fastly.jsdelivr.net/gh/caomei3323886539-dev/Ayer-StarRadio@pages/radio-static-v2/"
    const val GCORE_BASE =
        "https://gcore.jsdelivr.net/gh/caomei3323886539-dev/Ayer-StarRadio@pages/radio-static-v2/"
    const val JSDELIVR_BASE =
        "https://cdn.jsdelivr.net/gh/caomei3323886539-dev/Ayer-StarRadio@pages/radio-static-v2/"
    const val GH_PROXY_BASE =
        "https://gh-proxy.com/https://raw.githubusercontent.com/caomei3323886539-dev/Ayer-StarRadio/pages/radio-static-v2/"
    const val OFFICIAL_BASE =
        "https://caomei3323886539-dev.github.io/Ayer-StarRadio/"
    const val RAW_GITHUB_BASE =
        "https://raw.githubusercontent.com/caomei3323886539-dev/Ayer-StarRadio/pages/radio-static-v2/"

    const val CATALOG_RELATIVE_PATH = "data/tracks.json"
    const val CACHE_KEY_PREFIX = "starradio:"
    const val CATALOG_CACHE_BUST_PARAM = "_t"

    /** 音频、封面、歌词与离线下载使用的媒体线路。 */
    val BASES: List<String> = listOf(
        FASTLY_BASE,
        GCORE_BASE,
        JSDELIVR_BASE,
        GH_PROXY_BASE,
        OFFICIAL_BASE,
    )

    /**
     * 曲库目录实时线路。每次刷新都从低缓存源重新尝试，不沿用媒体首选 CDN。
     * `ghfast.top` 未列入：对 `raw.githubusercontent.com` 包装地址实测 TLS 握手失败，不适合作为曲库源。
     */
    val CATALOG_BASES: List<String> = listOf(
        GH_PROXY_BASE,
        OFFICIAL_BASE,
        RAW_GITHUB_BASE,
        FASTLY_BASE,
        GCORE_BASE,
        JSDELIVR_BASE,
    )

    private val KNOWN_BASES_LONGEST_FIRST: List<String> =
        (BASES + CATALOG_BASES).distinct().sortedByDescending { it.length }

    private val preferredIndex = AtomicInteger(0)

    fun preferredBase(): String = BASES[preferredIndex.get().coerceIn(0, BASES.lastIndex)]

    fun preferredIndex(): Int = preferredIndex.get().coerceIn(0, BASES.lastIndex)

    fun catalogPreferredBase(): String = CATALOG_BASES.first()

    /**
     * 当前首选媒体源排在最前，其余源保持原始优先级顺序。
     */
    fun orderedBases(): List<String> {
        val preferred = preferredIndex()
        if (preferred == 0) return BASES
        val ordered = ArrayList<String>(BASES.size)
        ordered += BASES[preferred]
        BASES.forEachIndexed { index, base ->
            if (index != preferred) ordered += base
        }
        return ordered
    }

    fun isCatalogPath(relativePath: String): Boolean {
        val relative = relativePath.trim().removePrefix("./").removePrefix("/")
        return relative.equals(CATALOG_RELATIVE_PATH, ignoreCase = true)
    }

    fun isCatalogUrl(url: String): Boolean {
        val relative = extractRelativePath(url) ?: return false
        return isCatalogPath(relative)
    }

    /**
     * 识别已知媒体 / 曲库源，抽出相对路径（`data/tracks.json`、`music/...`、`covers/...`）。
     */
    fun extractRelativePath(url: String): String? {
        val cleaned = stripQueryAndFragment(url.trim())
        if (cleaned.isEmpty()) return null
        val match = matchingBase(cleaned) ?: return null
        val relative = cleaned.substring(match.length).removePrefix("/")
        return relative.ifBlank { "" }
    }

    fun matchingBase(url: String): String? {
        val cleaned = stripQueryAndFragment(url.trim())
        return KNOWN_BASES_LONGEST_FIRST.firstOrNull { base ->
            cleaned.startsWith(base, ignoreCase = true) ||
                cleaned.equals(base.trimEnd('/'), ignoreCase = true)
        }?.let { matched ->
            KNOWN_BASES_LONGEST_FIRST.first { it.equals(matched, ignoreCase = true) }
        }
    }

    fun resolve(relativePath: String): String {
        val raw = relativePath.trim()
        if (raw.isEmpty()) return preferredBase()
        if (raw.startsWith("http://", ignoreCase = true) || raw.startsWith("https://", ignoreCase = true)) {
            return rewriteToPreferred(raw)
        }
        if (raw.startsWith("//")) return rewriteToPreferred("https:$raw")
        // 本机音乐 / 离线缓存使用 content:// 与 file://，不能拼到 CDN 根路径上。
        if (raw.contains("://")) return encodeSpaces(raw)
        val relative = raw.removePrefix("./").removePrefix("/")
        if (isCatalogPath(relative)) return catalogPreferredBase() + encodeSpaces(relative)
        return preferredBase() + encodeSpaces(relative)
    }

    /**
     * 曲库目录请求 URL：固定从实时源列表的第一项出发，并附带时间戳以防中间缓存。
     */
    fun catalogRequestUrl(epochMs: Long = System.currentTimeMillis()): String =
        catalogPreferredBase() + CATALOG_RELATIVE_PATH + "?" + CATALOG_CACHE_BUST_PARAM + "=" + epochMs

    fun catalogCandidates(epochMs: Long = System.currentTimeMillis()): List<String> {
        val suffix = "?" + CATALOG_CACHE_BUST_PARAM + "=" + epochMs
        return CATALOG_BASES.map { base -> join(base, CATALOG_RELATIVE_PATH, suffix) }
    }

    /**
     * 把任意已知镜像 / 官方 URL 改写到对应线路的当前首选源；未知 URL 原样返回。
     * 曲库目录改写到实时源，媒体文件改写到媒体首选 CDN。
     */
    fun rewriteToPreferred(url: String): String {
        val relative = extractRelativePath(url) ?: return encodeSpaces(url.trim())
        val base = if (isCatalogPath(relative)) catalogPreferredBase() else preferredBase()
        return join(base, relative, queryAndFragment(url))
    }

    /**
     * 若 URL 属于已知源，返回对应线路的全部候选地址。
     * 曲库目录始终按实时源顺序展开，不受媒体首选 CDN 影响。
     */
    fun candidatesForUrl(url: String): List<String> {
        val relative = extractRelativePath(url) ?: return listOf(url)
        if (isCatalogPath(relative)) return catalogCandidatesForUrl(url)
        val suffix = queryAndFragment(url)
        return orderedBases().map { base -> join(base, relative, suffix) }
    }

    fun catalogCandidatesForUrl(url: String, epochMs: Long = System.currentTimeMillis()): List<String> {
        val existing = queryAndFragment(url)
        val suffix = if (existing.contains("$CATALOG_CACHE_BUST_PARAM=")) {
            existing
        } else {
            ensureCatalogCacheBust(existing, epochMs)
        }
        return CATALOG_BASES.map { base -> join(base, CATALOG_RELATIVE_PATH, suffix) }
    }

    fun markSuccess(baseUrl: String) {
        val index = indexOfBase(baseUrl) ?: return
        preferredIndex.set(index)
    }

    fun markFailure(baseUrl: String) {
        val failed = indexOfBase(baseUrl) ?: return
        val current = preferredIndex()
        if (failed != current) return
        preferredIndex.set((current + 1) % BASES.size)
    }

    /**
     * ExoPlayer SimpleCache / Coil 共用的稳定缓存键。
     * 任意镜像 URL 都会归一成 `starradio:<relativePath>`。
     */
    fun cacheKeyForUrl(url: String, fallbackKey: String? = null): String {
        val relative = extractRelativePath(url)
        if (relative != null) return CACHE_KEY_PREFIX + relative
        return fallbackKey ?: url
    }

    /**
     * Coil 磁盘缓存键：升级前封面按官方 github.io URL 落盘，继续沿用该键即可命中旧缓存。
     */
    fun coilCacheKey(url: String): String {
        val relative = extractRelativePath(url) ?: return url
        return OFFICIAL_BASE + encodeSpaces(relative)
    }

    fun isMirrorUrl(url: String): Boolean = extractRelativePath(url) != null

    fun shouldFailover(httpCode: Int): Boolean =
        httpCode == 403 || httpCode == 404 || httpCode >= 500

    fun resetForTests() {
        preferredIndex.set(0)
    }

    private fun indexOfBase(baseUrl: String): Int? {
        matchingBase(baseUrl)?.let { matched ->
            val mediaIndex = BASES.indexOfFirst { it.equals(matched, ignoreCase = true) }
            if (mediaIndex >= 0) return mediaIndex
        }
        val trimmed = baseUrl.trim().trimEnd('/')
        val index = BASES.indexOfFirst { it.trimEnd('/').equals(trimmed, ignoreCase = true) }
        return index.takeIf { it >= 0 }
    }

    private fun join(base: String, relative: String, suffix: String): String {
        val path = encodeSpaces(relative.removePrefix("/"))
        return base + path + suffix
    }

    private fun encodeSpaces(value: String): String = value.replace(" ", "%20")

    private fun stripQueryAndFragment(url: String): String =
        url.substringBefore('#').substringBefore('?')

    private fun queryAndFragment(url: String): String {
        val hash = url.indexOf('#')
        val query = url.indexOf('?')
        val start = when {
            query >= 0 && (hash < 0 || query < hash) -> query
            hash >= 0 -> hash
            else -> return ""
        }
        return url.substring(start)
    }

    private fun ensureCatalogCacheBust(suffix: String, epochMs: Long): String {
        val bust = CATALOG_CACHE_BUST_PARAM + "=" + epochMs
        if (suffix.isBlank()) return "?$bust"
        val fragment = suffix.substringAfter('#', missingDelimiterValue = "")
        val query = suffix.substringBefore('#').removePrefix("?")
        val params = query.split('&').filter { it.isNotBlank() && !it.startsWith("$CATALOG_CACHE_BUST_PARAM=") }
        val rebuilt = (params + bust).joinToString("&")
        return if (fragment.isBlank() && !suffix.contains('#')) "?$rebuilt" else "?$rebuilt#$fragment"
    }
}

/**
 * 拦截已知曲库源：
 * - `data/tracks.json` 走实时低缓存线路，失败后按 [StarRadioMirrorRouter.CATALOG_BASES] 转移；
 * - 音频 / 封面 / 歌词仍改写到当前最快媒体 CDN，失败后按 [StarRadioMirrorRouter.orderedBases] 重试。
 *
 * 曲库同步成功或失败都不会改写媒体首选线路，避免目录走 gh-proxy 后把大文件拉慢，
 * 也避免音频命中 jsDelivr 后把 tracks.json 锁进 12 小时 CDN 缓存。
 * 重试时保留 Range 等请求头，保证 ExoPlayer 分段拉流与拖动进度仍然可用。
 */
class StarRadioMirrorFailoverInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val originalUrl = original.url.toString()
        if (!StarRadioMirrorRouter.isMirrorUrl(originalUrl)) {
            return chain.proceed(original)
        }

        val catalogRequest = StarRadioMirrorRouter.isCatalogUrl(originalUrl)
        val candidates = StarRadioMirrorRouter.candidatesForUrl(originalUrl)
        var lastException: IOException? = null
        var lastResponse: Response? = null

        candidates.forEachIndexed { index, candidate ->
            lastResponse?.close()
            lastResponse = null
            val nextUrl = candidate.toHttpUrlOrNull()
            if (nextUrl == null) {
                if (!catalogRequest) {
                    StarRadioMirrorRouter.matchingBase(candidate)?.let { StarRadioMirrorRouter.markFailure(it) }
                }
                return@forEachIndexed
            }
            val requestBuilder = original.newBuilder().url(nextUrl)
            if (catalogRequest) {
                requestBuilder.header("Cache-Control", "no-cache")
                requestBuilder.header("Pragma", "no-cache")
            }
            val request = requestBuilder.build()
            try {
                val response = chain.proceed(request)
                val base = StarRadioMirrorRouter.matchingBase(candidate)
                if (StarRadioMirrorRouter.shouldFailover(response.code)) {
                    if (!catalogRequest && base != null) StarRadioMirrorRouter.markFailure(base)
                    if (index < candidates.lastIndex) {
                        lastResponse = response
                        return@forEachIndexed
                    }
                }
                if (!catalogRequest && response.isSuccessful && base != null) {
                    StarRadioMirrorRouter.markSuccess(base)
                }
                return response
            } catch (e: IOException) {
                if (!catalogRequest) {
                    StarRadioMirrorRouter.matchingBase(candidate)?.let { StarRadioMirrorRouter.markFailure(it) }
                }
                lastException = e
                if (index == candidates.lastIndex) throw e
            }
        }

        lastResponse?.let { return it }
        throw lastException ?: IOException(if (catalogRequest) "曲库目录全部线路不可用" else "曲库镜像全部不可用")
    }
}
