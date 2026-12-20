package com.ayer.starradio.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

/** GitHub 最新 Release 的摘要信息。 */
data class ReleaseInfo(
    val tagName: String,
    val name: String,
    val body: String,
    val htmlUrl: String,
    /** 直链 .apk 资源地址（若有） */
    val apkUrl: String?,
    /** GitHub asset digest 中的 SHA-256（若有） */
    val apkSha256: String? = null,
) {
    /** 下载按钮目标：优先直链 APK，回退 Release 页面。 */
    val downloadUrl: String get() = apkUrl ?: htmlUrl
}

sealed interface UpdateCheckResult {
    data class UpdateAvailable(val release: ReleaseInfo) : UpdateCheckResult
    data class UpToDate(val release: ReleaseInfo) : UpdateCheckResult
    data class Failed(val reason: String) : UpdateCheckResult
}

/**
 * App 内检查更新：拉取 GitHub Releases latest 并与当前版本做语义化比较。
 * 国内网络优先走 HTTPS 镜像，6 秒连接超时后快速切换，最后回退官方地址。
 * 所有网络/解析异常都被捕获并返回 [UpdateCheckResult.Failed]，调用方决定是否静默。
 */
class AppUpdateChecker(
    private val currentVersion: String,
    private val client: OkHttpClient = defaultClient(),
    private val latestUrl: String = LATEST_RELEASE_URL,
    private val context: Context? = null,
) {
    companion object {
        const val LATEST_RELEASE_URL =
            "https://api.github.com/repos/caomei3323886539-dev/Ayer-StarRadio-Android/releases/latest"
        const val LATEST_RELEASE_PAGE_URL =
            "https://github.com/caomei3323886539-dev/Ayer-StarRadio-Android/releases/latest"
        const val RELEASES_PAGE_URL =
            "https://github.com/caomei3323886539-dev/Ayer-StarRadio-Android/releases"
        const val MIRROR_CONNECT_TIMEOUT_SECONDS = 6L

        private val json = Json { ignoreUnknownKeys = true; isLenient = true }

        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(MIRROR_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        /** 解析 GitHub Release JSON；草稿版本视为无效。 */
        fun parseRelease(raw: String): ReleaseInfo? = runCatching {
            val obj = json.parseToJsonElement(raw) as? JsonObject ?: return null
            if ((obj["draft"] as? JsonPrimitive)?.booleanOrNull == true) return null
            val tag = (obj["tag_name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: (obj["name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
                ?: return null
            val apkAsset = (obj["assets"] as? JsonArray).orEmpty()
                .mapNotNull { it as? JsonObject }
                .firstOrNull { asset ->
                    val n = (asset["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
                    n.endsWith(".apk", ignoreCase = true)
                }
            val apk = apkAsset
                ?.let { (it["browser_download_url"] as? JsonPrimitive)?.contentOrNull }
                ?.takeIf { it.startsWith("https://") }
            val sha = ApkUpdateVerifier.normalizeSha256(
                (apkAsset?.get("digest") as? JsonPrimitive)?.contentOrNull,
            )
            ReleaseInfo(
                tagName = tag,
                name = (obj["name"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: tag,
                body = (obj["body"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                htmlUrl = (obj["html_url"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() } ?: RELEASES_PAGE_URL,
                apkUrl = apk,
                apkSha256 = sha,
            )
        }.getOrNull()

        /**
         * 镜像友好的 latest 页面回退：从跳转后的 tag 页或 HTML 中提取版本与 APK 直链。
         */
        fun parseReleasePage(html: String, resolvedUrl: String? = null): ReleaseInfo? {
            val tagFromUrl = resolvedUrl
                ?.substringAfter("/releases/tag/", missingDelimiterValue = "")
                ?.substringBefore('?')
                ?.substringBefore('#')
                ?.trim()
                ?.takeIf { it.isNotBlank() && !it.contains('/') }
            val tagFromHtml = TAG_IN_HTML.find(html)?.groupValues?.getOrNull(1)
            val tag = tagFromUrl ?: tagFromHtml ?: return null
            val apk = APK_IN_HTML.findAll(html)
                .map { it.value.replace("&amp;", "&") }
                .firstOrNull { it.startsWith("https://") && it.endsWith(".apk", ignoreCase = true) }
                ?: APK_PATH_IN_HTML.find(html)?.groupValues?.getOrNull(1)?.let { path ->
                    "https://github.com$path"
                }
            val htmlUrl = "https://github.com/caomei3323886539-dev/Ayer-StarRadio-Android/releases/tag/$tag"
            return ReleaseInfo(
                tagName = tag,
                name = tag,
                body = "",
                htmlUrl = htmlUrl,
                apkUrl = apk?.takeIf { it.startsWith("https://") },
            )
        }

        fun evaluate(currentVersion: String, release: ReleaseInfo): UpdateCheckResult =
            if (SemVer.isNewer(release.tagName, currentVersion)) {
                UpdateCheckResult.UpdateAvailable(release)
            } else {
                UpdateCheckResult.UpToDate(release)
            }

        private val TAG_IN_HTML = Regex("""/releases/tag/([A-Za-z0-9._+-]+)""")
        private val APK_IN_HTML = Regex("""https://github\.com/[^"'\\\s]+/releases/download/[^"'\\\s]+\.apk""", RegexOption.IGNORE_CASE)
        private val APK_PATH_IN_HTML = Regex("""(/[^"'\\\s]+/releases/download/[^"'\\\s]+\.apk)""", RegexOption.IGNORE_CASE)
    }

    suspend fun check(): UpdateCheckResult = withContext(Dispatchers.IO) {
        val ctx = context
        if (ctx != null && !NetworkAvailability.hasInternet(ctx)) {
            return@withContext UpdateCheckResult.Failed("当前无可用网络")
        }
        var lastFailure = "网络异常"
        var sawOfficialNotFound = false
        for (url in ChinaGithubMirrors.candidates(latestUrl)) {
            when (val fetched = fetchJson(url)) {
                is FetchOutcome.Ok -> {
                    val release = parseRelease(fetched.body)
                    if (release != null) return@withContext evaluate(currentVersion, release)
                    lastFailure = "版本信息解析失败"
                }
                is FetchOutcome.NotFound -> {
                    if (url == latestUrl) sawOfficialNotFound = true
                    lastFailure = "暂无已发布版本"
                }
                is FetchOutcome.HttpError -> lastFailure = "服务器响应 " + fetched.code
                is FetchOutcome.NetworkError -> lastFailure = fetched.reason
            }
        }
        for (url in ChinaGithubMirrors.candidates(LATEST_RELEASE_PAGE_URL)) {
            when (val fetched = fetchPage(url)) {
                is FetchOutcome.Ok -> {
                    val release = parseReleasePage(fetched.body, fetched.resolvedUrl)
                    if (release != null) return@withContext evaluate(currentVersion, release)
                    lastFailure = "版本信息解析失败"
                }
                is FetchOutcome.NotFound -> lastFailure = "暂无已发布版本"
                is FetchOutcome.HttpError -> lastFailure = "服务器响应 " + fetched.code
                is FetchOutcome.NetworkError -> lastFailure = fetched.reason
            }
        }
        if (sawOfficialNotFound) UpdateCheckResult.Failed("暂无已发布版本")
        else UpdateCheckResult.Failed(lastFailure)
    }

    private fun fetchJson(url: String): FetchOutcome = fetch(url, accept = "application/vnd.github+json")

    private fun fetchPage(url: String): FetchOutcome = fetch(url, accept = "text/html,application/xhtml+xml")

    private fun fetch(url: String, accept: String): FetchOutcome = runCatching {
        val req = Request.Builder()
            .url(url)
            .header("Accept", accept)
            .header("User-Agent", "Ayer-StarRadio-Android")
            .build()
        client.newCall(req).execute().use { resp ->
            val resolved = resp.request.url.toString()
            when {
                resp.code == 404 -> FetchOutcome.NotFound
                !resp.isSuccessful -> FetchOutcome.HttpError(resp.code)
                else -> FetchOutcome.Ok(resp.body?.string().orEmpty(), resolved)
            }
        }
    }.getOrElse { FetchOutcome.NetworkError(it.message ?: "网络异常") }

    private sealed interface FetchOutcome {
        data class Ok(val body: String, val resolvedUrl: String) : FetchOutcome
        data object NotFound : FetchOutcome
        data class HttpError(val code: Int) : FetchOutcome
        data class NetworkError(val reason: String) : FetchOutcome
    }
}

/**
 * 语义化版本号：支持 v1.2.0-beta1、1.2.0、1.1.0-beta1、v1.2、带 +build 元数据等写法。
 * 规则（遵循 SemVer）：
 * - 主版本号逐段按数字比较，缺失段按 0；
 * - 正式版 > 同号预发布版（1.2.0 > 1.2.0-beta1）；
 * - 预发布标识按「字母部分 + 数字部分」自然排序：alpha < beta < rc，beta1 < beta2 < beta10。
 */
data class SemVer(
    val numbers: List<Int>,
    val preRelease: String?,
) : Comparable<SemVer> {

    override fun compareTo(other: SemVer): Int {
        val n = maxOf(numbers.size, other.numbers.size, 3)
        for (i in 0 until n) {
            val a = numbers.getOrElse(i) { 0 }
            val b = other.numbers.getOrElse(i) { 0 }
            if (a != b) return a.compareTo(b)
        }
        val pa = preRelease
        val pb = other.preRelease
        return when {
            pa == null && pb == null -> 0
            pa == null -> 1
            pb == null -> -1
            else -> comparePreRelease(pa, pb)
        }
    }

    companion object {
        fun parse(raw: String?): SemVer? {
            if (raw.isNullOrBlank()) return null
            var s = raw.trim()
            if (s.startsWith("v", ignoreCase = true)) s = s.substring(1)
            s = s.substringBefore('+').substringBefore(' ')
            if (s.isEmpty()) return null
            val core = s.substringBefore('-')
            val pre = s.substringAfter('-', "").takeIf { it.isNotBlank() }
            val parts = core.split('.')
            if (parts.isEmpty() || parts.any { it.isEmpty() || it.any { c -> !c.isDigit() } }) return null
            val nums = parts.map { it.toIntOrNull() ?: return null }
            return SemVer(nums, pre?.lowercase())
        }

        /** 若无法解析任一版本，返回 0（视为相同，不会误报更新）。 */
        fun compare(a: String?, b: String?): Int {
            val va = parse(a) ?: return 0
            val vb = parse(b) ?: return 0
            return va.compareTo(vb)
        }

        fun isNewer(candidate: String?, current: String?): Boolean {
            val c = parse(candidate) ?: return false
            val cur = parse(current) ?: return false
            return c > cur
        }

        private val tokenRegex = Regex("[a-z]+|\\d+")

        private fun comparePreRelease(a: String, b: String): Int {
            val ta = tokenRegex.findAll(a).map { it.value }.toList()
            val tb = tokenRegex.findAll(b).map { it.value }.toList()
            val n = minOf(ta.size, tb.size)
            for (i in 0 until n) {
                val x = ta[i]
                val y = tb[i]
                val xn = x.toLongOrNull()
                val yn = y.toLongOrNull()
                val c = when {
                    xn != null && yn != null -> xn.compareTo(yn)
                    xn != null -> -1 // 数字标识优先级低于字母标识
                    yn != null -> 1
                    else -> x.compareTo(y)
                }
                if (c != 0) return c
            }
            return ta.size.compareTo(tb.size)
        }
    }
}
