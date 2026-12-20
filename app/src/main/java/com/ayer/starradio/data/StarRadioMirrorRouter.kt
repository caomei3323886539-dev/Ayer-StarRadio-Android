package com.ayer.starradio.data

import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

/**
 * 国内网络访问静态曲库时的多 CDN 路由：
 * Fastly / Gcore / jsDelivr / gh-proxy 优先，官方 GitHub Pages 兜底。
 *
 * 音频、封面、tracks.json 与离线下载共用同一份“当前最快可用源”，
 * 任一请求成功或失败都会立刻更新后续请求的首选线路。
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

    const val CATALOG_RELATIVE_PATH = "data/tracks.json"
    const val CACHE_KEY_PREFIX = "starradio:"

    val BASES: List<String> = listOf(
        FASTLY_BASE,
        GCORE_BASE,
        JSDELIVR_BASE,
        GH_PROXY_BASE,
        OFFICIAL_BASE,
    )

    private val preferredIndex = AtomicInteger(0)

    fun preferredBase(): String = BASES[preferredIndex.get().coerceIn(0, BASES.lastIndex)]

    fun preferredIndex(): Int = preferredIndex.get().coerceIn(0, BASES.lastIndex)

    /**
     * 当前首选源排在最前，其余源保持原始优先级顺序。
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

    /**
     * 识别五个已知源，抽出相对路径（`data/tracks.json`、`music/...`、`covers/...`）。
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
        return BASES.firstOrNull { base ->
            cleaned.startsWith(base, ignoreCase = true) ||
                cleaned.equals(base.trimEnd('/'), ignoreCase = true)
        }?.let { matched ->
            // 返回规范化后的 BASES 条目，避免大小写差异影响后续拼接。
            BASES.first { it.equals(matched, ignoreCase = true) }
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
        return preferredBase() + encodeSpaces(relative)
    }

    /**
     * 把任意已知镜像 / 官方 URL 改写到当前首选源；未知 URL 原样返回。
     */
    fun rewriteToPreferred(url: String): String {
        val relative = extractRelativePath(url) ?: return encodeSpaces(url.trim())
        return join(preferredBase(), relative, queryAndFragment(url))
    }

    /**
     * 若 URL 属于已知源，返回从当前首选源开始的全部镜像地址。
     */
    fun candidatesForUrl(url: String): List<String> {
        val relative = extractRelativePath(url) ?: return listOf(url)
        val suffix = queryAndFragment(url)
        return orderedBases().map { base -> join(base, relative, suffix) }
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
            return BASES.indexOf(matched).takeIf { it >= 0 }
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
}

/**
 * 拦截五个已知曲库源：先改写到当前最快线路，失败后按 [StarRadioMirrorRouter.orderedBases]
 * 透明重试。重试时保留 Range 等请求头，保证 ExoPlayer 分段拉流与拖动进度仍然可用。
 */
class StarRadioMirrorFailoverInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val original = chain.request()
        val originalUrl = original.url.toString()
        if (!StarRadioMirrorRouter.isMirrorUrl(originalUrl)) {
            return chain.proceed(original)
        }

        val candidates = StarRadioMirrorRouter.candidatesForUrl(originalUrl)
        var lastException: IOException? = null
        var lastResponse: Response? = null

        candidates.forEachIndexed { index, candidate ->
            lastResponse?.close()
            lastResponse = null
            val nextUrl = candidate.toHttpUrlOrNull()
            if (nextUrl == null) {
                StarRadioMirrorRouter.matchingBase(candidate)?.let { StarRadioMirrorRouter.markFailure(it) }
                return@forEachIndexed
            }
            val request = original.newBuilder().url(nextUrl).build()
            try {
                val response = chain.proceed(request)
                val base = StarRadioMirrorRouter.matchingBase(candidate)
                if (StarRadioMirrorRouter.shouldFailover(response.code)) {
                    if (base != null) StarRadioMirrorRouter.markFailure(base)
                    if (index < candidates.lastIndex) {
                        lastResponse = response
                        return@forEachIndexed
                    }
                }
                if (response.isSuccessful && base != null) {
                    StarRadioMirrorRouter.markSuccess(base)
                }
                return response
            } catch (e: IOException) {
                StarRadioMirrorRouter.matchingBase(candidate)?.let { StarRadioMirrorRouter.markFailure(it) }
                lastException = e
                if (index == candidates.lastIndex) throw e
            }
        }

        lastResponse?.let { return it }
        throw lastException ?: IOException("曲库镜像全部不可用")
    }
}
