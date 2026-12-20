package com.ayer.starradio.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun stripsLeadingVAndComparesCore() {
        assertTrue(SemVer.isNewer("v1.2.0", "1.1.0-beta1"))
        assertTrue(SemVer.isNewer("v1.2.0-beta1", "1.1.0-beta1"))
        assertEquals(0, SemVer.compare("v1.2.0-beta1", "1.2.0-beta1"))
        assertFalse(SemVer.isNewer("v1.1.0-beta1", "1.2.0-beta1"))
    }

    @Test
    fun releaseIsNewerThanSamePreRelease() {
        assertTrue(SemVer.isNewer("1.2.0", "1.2.0-beta1"))
        assertFalse(SemVer.isNewer("1.2.0-beta1", "1.2.0"))
        assertTrue(SemVer.compare("1.2.0-beta1", "1.2.0-alpha9") > 0)
        assertTrue(SemVer.compare("1.2.0-rc1", "1.2.0-beta3") > 0)
    }

    @Test
    fun preReleaseNumbersSortNaturally() {
        assertTrue(SemVer.compare("1.2.0-beta2", "1.2.0-beta1") > 0)
        assertTrue(SemVer.compare("1.2.0-beta10", "1.2.0-beta2") > 0)
        assertTrue(SemVer.compare("1.0.0-alpha10", "1.0.0-alpha9") > 0)
    }

    @Test
    fun missingSegmentsAreZeroAndBuildMetadataIgnored() {
        assertEquals(0, SemVer.compare("1.2", "1.2.0"))
        assertEquals(0, SemVer.compare("1.2.0+build5", "v1.2.0"))
        assertTrue(SemVer.isNewer("2.0", "1.9.9"))
    }

    @Test
    fun invalidVersionsNeverReportUpdate() {
        assertNull(SemVer.parse("latest"))
        assertNull(SemVer.parse(""))
        assertFalse(SemVer.isNewer("unknown", "1.2.0-beta1"))
        assertFalse(SemVer.isNewer("1.3.0", null))
    }

    @Test
    fun parsesGitHubReleaseAndPrefersApkAsset() {
        val raw = """
            {"tag_name":"v1.3.0","name":"v1.3.0","draft":false,"body":"notes",
             "html_url":"https://github.com/x/y/releases/tag/v1.3.0",
             "assets":[{"name":"notes.txt","browser_download_url":"https://example.com/n.txt"},
                       {"name":"Ayer-StarRadio-Android-1.3.0.apk","browser_download_url":"https://github.com/x/y/releases/download/v1.3.0/a.apk"}]}
        """.trimIndent()
        val release = AppUpdateChecker.parseRelease(raw)!!
        assertEquals("v1.3.0", release.tagName)
        assertEquals("https://github.com/x/y/releases/download/v1.3.0/a.apk", release.downloadUrl)
        assertTrue(AppUpdateChecker.evaluate("1.2.0-beta1", release) is UpdateCheckResult.UpdateAvailable)
        assertTrue(AppUpdateChecker.evaluate("1.3.0", release) is UpdateCheckResult.UpToDate)
    }

    @Test
    fun parsesSha256DigestWhenPresent() {
        val raw = """
            {"tag_name":"v1.3.0","html_url":"https://github.com/x/y/releases/tag/v1.3.0",
             "assets":[{"name":"a.apk","browser_download_url":"https://github.com/x/y/releases/download/v1.3.0/a.apk",
                        "digest":"sha256:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"}]}
        """.trimIndent()
        val release = AppUpdateChecker.parseRelease(raw)!!
        assertEquals("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", release.apkSha256)
    }

    @Test
    fun parsesLatestReleasePageFallback() {
        val html = """
            <a href="/caomei3323886539-dev/Ayer-StarRadio-Android/releases/tag/v1.3.0">v1.3.0</a>
            <a href="https://github.com/caomei3323886539-dev/Ayer-StarRadio-Android/releases/download/v1.3.0/app.apk">apk</a>
        """.trimIndent()
        val release = AppUpdateChecker.parseReleasePage(
            html,
            "https://github.com/caomei3323886539-dev/Ayer-StarRadio-Android/releases/tag/v1.3.0",
        )!!
        assertEquals("v1.3.0", release.tagName)
        assertEquals(
            "https://github.com/caomei3323886539-dev/Ayer-StarRadio-Android/releases/download/v1.3.0/app.apk",
            release.apkUrl,
        )
    }

    @Test
    fun fallsBackToHtmlUrlWithoutApkAndRejectsDraft() {
        val noApk = """{"tag_name":"v1.3.0","html_url":"https://github.com/x/y/releases/tag/v1.3.0","assets":[]}"""
        assertEquals("https://github.com/x/y/releases/tag/v1.3.0", AppUpdateChecker.parseRelease(noApk)!!.downloadUrl)
        assertNull(AppUpdateChecker.parseRelease("""{"tag_name":"v9.0.0","draft":true}"""))
        assertNull(AppUpdateChecker.parseRelease("not json"))
    }
}
