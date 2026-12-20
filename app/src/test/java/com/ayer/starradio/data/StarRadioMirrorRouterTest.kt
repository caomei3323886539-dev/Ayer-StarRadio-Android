package com.ayer.starradio.data

import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class StarRadioMirrorRouterTest {

    @Before
    fun resetRouter() {
        StarRadioMirrorRouter.resetForTests()
    }

    @Test
    fun orderedBasesStartWithFastlyByDefault() {
        assertEquals(StarRadioMirrorRouter.BASES, StarRadioMirrorRouter.orderedBases())
        assertEquals(StarRadioMirrorRouter.FASTLY_BASE, StarRadioMirrorRouter.preferredBase())
        assertEquals(5, StarRadioMirrorRouter.BASES.size)
        assertEquals(StarRadioMirrorRouter.OFFICIAL_BASE, StarRadioMirrorRouter.BASES.last())
    }

    @Test
    fun markSuccessPromotesWorkingCdnAndReordersBases() {
        StarRadioMirrorRouter.markSuccess(StarRadioMirrorRouter.JSDELIVR_BASE)
        assertEquals(StarRadioMirrorRouter.JSDELIVR_BASE, StarRadioMirrorRouter.preferredBase())
        assertEquals(
            listOf(
                StarRadioMirrorRouter.JSDELIVR_BASE,
                StarRadioMirrorRouter.FASTLY_BASE,
                StarRadioMirrorRouter.GCORE_BASE,
                StarRadioMirrorRouter.GH_PROXY_BASE,
                StarRadioMirrorRouter.OFFICIAL_BASE,
            ),
            StarRadioMirrorRouter.orderedBases(),
        )
    }

    @Test
    fun markFailureDemotesPreferredCdnSoNextRequestUsesNextMirror() {
        StarRadioMirrorRouter.markFailure(StarRadioMirrorRouter.FASTLY_BASE)
        assertEquals(StarRadioMirrorRouter.GCORE_BASE, StarRadioMirrorRouter.preferredBase())
        assertEquals(StarRadioMirrorRouter.GCORE_BASE, StarRadioMirrorRouter.orderedBases().first())

        StarRadioMirrorRouter.markFailure(StarRadioMirrorRouter.OFFICIAL_BASE)
        assertEquals(
            "非当前首选源失败时不应改写首选线路",
            StarRadioMirrorRouter.GCORE_BASE,
            StarRadioMirrorRouter.preferredBase(),
        )
    }

    @Test
    fun extractRelativePathRecognizesAllFiveBases() {
        val relative = "covers/f4e4b75a-a788-4c41-b643-70c75f57b725.webp"
        StarRadioMirrorRouter.BASES.forEach { base ->
            assertEquals(relative, StarRadioMirrorRouter.extractRelativePath(base + relative))
        }
        assertEquals(
            "data/tracks.json",
            StarRadioMirrorRouter.extractRelativePath(
                StarRadioMirrorRouter.OFFICIAL_BASE + "data/tracks.json?ts=1",
            ),
        )
        assertEquals(
            "music/demo.mp3",
            StarRadioMirrorRouter.extractRelativePath(
                StarRadioMirrorRouter.GH_PROXY_BASE + "music/demo.mp3",
            ),
        )
        assertNull(StarRadioMirrorRouter.extractRelativePath("https://example.com/music/demo.mp3"))
        assertNull(StarRadioMirrorRouter.extractRelativePath("file:///sdcard/song.mp3"))
    }

    @Test
    fun extractRelativePathSurvivesOkHttpUrlNormalization() {
        val relative = "music/demo.mp3"
        StarRadioMirrorRouter.BASES.forEach { base ->
            val normalized = (base + relative).toHttpUrl().toString()
            assertEquals(relative, StarRadioMirrorRouter.extractRelativePath(normalized))
        }
    }

    @Test
    fun candidatesForUrlStartFromPreferredBaseAndCoverEveryMirror() {
        StarRadioMirrorRouter.markSuccess(StarRadioMirrorRouter.GH_PROXY_BASE)
        val official = StarRadioMirrorRouter.OFFICIAL_BASE + "music/demo.mp3"
        val candidates = StarRadioMirrorRouter.candidatesForUrl(official)
        assertEquals(5, candidates.size)
        assertEquals(StarRadioMirrorRouter.GH_PROXY_BASE + "music/demo.mp3", candidates.first())
        assertEquals(
            StarRadioMirrorRouter.BASES.map { it + "music/demo.mp3" }.toSet(),
            candidates.toSet(),
        )
        assertEquals(
            listOf("https://example.com/a.mp3"),
            StarRadioMirrorRouter.candidatesForUrl("https://example.com/a.mp3"),
        )
    }

    @Test
    fun resolveAndRewriteGithubIoUrlsOntoPreferredCdn() {
        val resolvedCover = StarRadioMirrorRouter.resolve("covers/demo.webp")
        assertEquals(StarRadioMirrorRouter.FASTLY_BASE + "covers/demo.webp", resolvedCover)

        val rewritten = resolveUrl("https://caomei3323886539-dev.github.io/Ayer-StarRadio/music/demo.mp3")
        assertEquals(StarRadioMirrorRouter.FASTLY_BASE + "music/demo.mp3", rewritten)

        StarRadioMirrorRouter.markSuccess(StarRadioMirrorRouter.GCORE_BASE)
        assertEquals(
            StarRadioMirrorRouter.GCORE_BASE + "data/tracks.json",
            StarRadioMirrorRouter.resolve(StarRadioMirrorRouter.CATALOG_RELATIVE_PATH),
        )
        assertEquals(
            StarRadioMirrorRouter.GCORE_BASE + "covers/demo.webp",
            resolveUrl("/covers/demo.webp"),
        )
        assertEquals("content://media/1", resolveUrl("content://media/1"))
    }

    @Test
    fun cacheKeysStayStableAcrossMirrorSwitches() {
        val fastly = StarRadioMirrorRouter.FASTLY_BASE + "music/demo.mp3"
        val official = StarRadioMirrorRouter.OFFICIAL_BASE + "music/demo.mp3"
        val proxy = StarRadioMirrorRouter.GH_PROXY_BASE + "music/demo.mp3"
        val expected = "starradio:music/demo.mp3"
        assertEquals(expected, StarRadioMirrorRouter.cacheKeyForUrl(fastly))
        assertEquals(expected, StarRadioMirrorRouter.cacheKeyForUrl(official))
        assertEquals(expected, StarRadioMirrorRouter.cacheKeyForUrl(proxy))
        assertEquals(
            StarRadioMirrorRouter.OFFICIAL_BASE + "covers/demo.webp",
            StarRadioMirrorRouter.coilCacheKey(StarRadioMirrorRouter.FASTLY_BASE + "covers/demo.webp"),
        )
        assertEquals(
            "https://example.com/x.mp3",
            StarRadioMirrorRouter.cacheKeyForUrl("https://example.com/x.mp3"),
        )
        assertTrue(StarRadioMirrorRouter.shouldFailover(403))
        assertTrue(StarRadioMirrorRouter.shouldFailover(404))
        assertTrue(StarRadioMirrorRouter.shouldFailover(502))
        assertFalse(StarRadioMirrorRouter.shouldFailover(200))
        assertFalse(StarRadioMirrorRouter.shouldFailover(206))
        assertFalse(StarRadioMirrorRouter.shouldFailover(416))
    }
}
