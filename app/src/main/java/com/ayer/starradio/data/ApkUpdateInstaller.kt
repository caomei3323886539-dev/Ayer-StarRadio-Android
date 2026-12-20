package com.ayer.starradio.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit
import kotlin.coroutines.coroutineContext

data class ApkDownloadProgress(
    val bytesRead: Long,
    val totalBytes: Long,
) {
    val fraction: Float
        get() = if (totalBytes > 0L) (bytesRead.toDouble() / totalBytes.toDouble()).toFloat().coerceIn(0f, 1f) else 0f
}

/**
 * 通过国内 HTTPS 镜像下载 APK，校验通过后再交给系统安装器。
 * 镜像不可信，校验失败会自动尝试下一个候选地址。
 */
class ApkUpdateInstaller(
    context: Context,
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(AppUpdateChecker.MIRROR_CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .followRedirects(true)
        .followSslRedirects(true)
        .build(),
) {
    private val app = context.applicationContext
    private val downloadDir = File(app.cacheDir, APK_DIR_NAME).apply { mkdirs() }

    companion object {
        const val APK_DIR_NAME = "apk_updates"
        const val APK_FILE_NAME = "Ayer-StarRadio-Android-update.apk"
        const val FILE_PROVIDER_AUTHORITY_SUFFIX = ".fileprovider"
    }

    suspend fun downloadAndVerify(
        release: ReleaseInfo,
        onProgress: (ApkDownloadProgress) -> Unit = {},
    ): Result<File> = withContext(Dispatchers.IO) {
        val official = release.apkUrl?.takeIf { ChinaGithubMirrors.isHttpsUrl(it) }
            ?: return@withContext Result.failure(IllegalArgumentException("没有可下载的 APK 直链"))
        if (!NetworkAvailability.hasInternet(app)) {
            return@withContext Result.failure(IllegalStateException("当前无可用网络"))
        }
        var lastError: String = "下载失败"
        for (url in ChinaGithubMirrors.candidates(official)) {
            coroutineContext.ensureActive()
            val part = File(downloadDir, APK_FILE_NAME + ".part")
            val target = File(downloadDir, APK_FILE_NAME)
            try {
                downloadDir.mkdirs()
                if (part.exists()) part.delete()
                downloadTo(url, part, onProgress)
                if (target.exists()) target.delete()
                if (!part.renameTo(target)) {
                    part.copyTo(target, overwrite = true)
                    part.delete()
                }
                val verified = ApkUpdateVerifier.verify(app, target, release.apkSha256)
                if (verified.ok) return@withContext Result.success(target)
                lastError = verified.reason ?: "安装包校验失败"
                target.delete()
            } catch (t: Throwable) {
                lastError = t.message ?: "网络异常"
                runCatching { part.delete() }
            }
        }
        Result.failure(IllegalStateException(lastError))
    }

    fun canRequestInstall(): Boolean =
        if (Build.VERSION.SDK_INT >= 26) app.packageManager.canRequestPackageInstalls() else true

    fun unknownSourcesIntent(): Intent =
        Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${app.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun installIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            app,
            app.packageName + FILE_PROVIDER_AUTHORITY_SUFFIX,
            apkFile,
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private suspend fun downloadTo(
        url: String,
        dest: File,
        onProgress: (ApkDownloadProgress) -> Unit,
    ) {
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "Ayer-StarRadio-Android")
            .header("Accept", "application/vnd.android.package-archive,application/octet-stream,*/*")
            .build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            val body = resp.body ?: error("下载响应为空")
            val total = body.contentLength()
            FileOutputStream(dest).use { out ->
                body.byteStream().use { input ->
                    val buf = ByteArray(16 * 1024)
                    var read = 0L
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        read += n
                        onProgress(ApkDownloadProgress(read, total))
                    }
                    out.flush()
                }
            }
            if (dest.length() <= 0L) error("下载文件为空")
            // 镜像若返回 HTML 错误页，后续 APK 解析会失败；这里先挡掉明显的非 APK。
            dest.inputStream().use { input ->
                val magic = ByteArray(2)
                val n = input.read(magic)
                if (n < 2 || magic[0] != 'P'.code.toByte() || magic[1] != 'K'.code.toByte()) {
                    error("下载内容不是有效的 APK")
                }
            }
        }
    }
}
