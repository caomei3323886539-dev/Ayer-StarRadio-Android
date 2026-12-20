package com.ayer.starradio.data

/**
 * 国内网络访问 GitHub 时的 HTTPS 镜像候选。
 * 镜像只作为传输通道；APK 仍须在本地完成包名 / 版本 / 签名校验。
 */
object ChinaGithubMirrors {
    const val GH_PROXY_PREFIX = "https://gh-proxy.com/"
    const val GH_FAST_PREFIX = "https://ghfast.top/"

    val MIRROR_PREFIXES: List<String> = listOf(GH_PROXY_PREFIX, GH_FAST_PREFIX)

    fun isHttpsUrl(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true)

    fun wrap(prefix: String, officialUrl: String): String? {
        if (!isHttpsUrl(prefix) || !isHttpsUrl(officialUrl)) return null
        val normalized = if (prefix.endsWith("/")) prefix else "$prefix/"
        return normalized + officialUrl
    }

    /**
     * 镜像优先、官方 HTTPS 地址兜底。非 HTTPS 官方地址返回空列表，避免明文下载。
     */
    fun candidates(officialUrl: String): List<String> {
        if (!isHttpsUrl(officialUrl)) return emptyList()
        val mirrored = MIRROR_PREFIXES.mapNotNull { wrap(it, officialUrl) }
        return mirrored + officialUrl
    }
}
