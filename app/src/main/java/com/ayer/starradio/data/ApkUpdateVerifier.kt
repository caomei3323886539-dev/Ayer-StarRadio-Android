package com.ayer.starradio.data

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.security.MessageDigest

data class ApkVerifyResult(
    val ok: Boolean,
    val reason: String? = null,
)

/**
 * 镜像下载完成后的本地强校验：包名、versionCode、可选 SHA-256、签名证书必须与已安装应用一致。
 */
object ApkUpdateVerifier {

    fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buf = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                digest.update(buf, 0, n)
            }
        }
        return digest.digest().joinToString("") { b -> "%02x".format(b) }
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { b -> "%02x".format(b) }
    }

    fun normalizeSha256(raw: String?): String? {
        if (raw.isNullOrBlank()) return null
        val trimmed = raw.trim().removePrefix("sha256:").removePrefix("SHA256:").lowercase()
        return trimmed.takeIf { it.matches(Regex("[0-9a-f]{64}")) }
    }

    fun verify(
        context: Context,
        apkFile: File,
        expectedSha256: String? = null,
    ): ApkVerifyResult {
        if (!apkFile.isFile || apkFile.length() <= 0L) {
            return ApkVerifyResult(false, "安装包为空或不存在")
        }
        val expected = normalizeSha256(expectedSha256)
        if (expected != null) {
            val actual = sha256Hex(apkFile)
            if (!actual.equals(expected, ignoreCase = true)) {
                return ApkVerifyResult(false, "SHA-256 校验失败")
            }
        }
        val pm = context.packageManager
        val flags = signingFlags()
        val archive = pm.getPackageArchiveInfo(apkFile.absolutePath, flags)
            ?: return ApkVerifyResult(false, "无法解析安装包")
        archive.applicationInfo?.sourceDir = apkFile.absolutePath
        archive.applicationInfo?.publicSourceDir = apkFile.absolutePath
        if (archive.packageName != context.packageName) {
            return ApkVerifyResult(false, "安装包包名不匹配")
        }
        val installed = runCatching { pm.getPackageInfo(context.packageName, flags) }.getOrNull()
            ?: return ApkVerifyResult(false, "无法读取当前应用信息")
        if (versionCodeOf(archive) <= versionCodeOf(installed)) {
            return ApkVerifyResult(false, "安装包版本不高于当前版本")
        }
        val archiveCerts = signingCertDigests(archive)
        val installedCerts = signingCertDigests(installed)
        if (archiveCerts.isEmpty() || installedCerts.isEmpty() || archiveCerts != installedCerts) {
            return ApkVerifyResult(false, "签名证书与当前应用不一致")
        }
        return ApkVerifyResult(true)
    }

    fun versionCodeOf(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }

    fun signingCertDigests(info: PackageInfo): Set<String> {
        val signatures = if (Build.VERSION.SDK_INT >= 28) {
            info.signingInfo?.apkContentsSigners
        } else {
            null
        } ?: run {
            @Suppress("DEPRECATION")
            info.signatures
        }
        return signatures.orEmpty().map { sha256Hex(it.toByteArray()) }.toSet()
    }

    private fun signingFlags(): Int =
        if (Build.VERSION.SDK_INT >= 28) {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
}
