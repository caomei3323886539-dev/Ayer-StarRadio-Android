package com.ayer.starradio.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChinaGithubMirrorsTest {

    @Test
    fun buildsMirrorCandidatesThenOfficialHttpsFallback() {
        val official = "https://api.github.com/repos/caomei3323886539-dev/Ayer-StarRadio-Android/releases/latest"
        val candidates = ChinaGithubMirrors.candidates(official)
        assertEquals(
            listOf(
                "https://gh-proxy.com/$official",
                "https://ghfast.top/$official",
                official,
            ),
            candidates,
        )
        assertTrue(candidates.all { it.startsWith("https://") })
    }

    @Test
    fun apkDownloadUrlsStayHttpsAndKeepOfficialLast() {
        val apk = "https://github.com/caomei3323886539-dev/Ayer-StarRadio-Android/releases/download/v1.3.0/app.apk"
        val candidates = ChinaGithubMirrors.candidates(apk)
        assertEquals("https://gh-proxy.com/$apk", candidates[0])
        assertEquals("https://ghfast.top/$apk", candidates[1])
        assertEquals(apk, candidates.last())
        assertEquals(3, candidates.size)
    }

    @Test
    fun rejectsNonHttpsOfficialUrls() {
        assertTrue(ChinaGithubMirrors.candidates("http://github.com/x/y/releases/latest").isEmpty())
        assertTrue(ChinaGithubMirrors.candidates("ftp://github.com/x").isEmpty())
        assertEquals(null, ChinaGithubMirrors.wrap("https://gh-proxy.com/", "http://github.com/x"))
        assertEquals(null, ChinaGithubMirrors.wrap("http://gh-proxy.com/", "https://github.com/x"))
    }
}
