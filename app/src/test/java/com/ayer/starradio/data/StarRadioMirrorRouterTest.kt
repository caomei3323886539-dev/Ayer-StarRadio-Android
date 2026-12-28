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
    fun catalogBasesPreferLowCacheRealtimeSources() {
        assertEquals(
            listOf(
                StarRadioMirrorRouter.GH_PROXY_BASE,
                StarRadioMirrorRouter.OFFICIAL_BASE,
                StarRadioMirrorRouter.RAW_GITHUB_BASE,
                StarRadioMirrorRouter.FASTLY_BASE,
                StarRadioMirrorRouter.GCORE_BASE,
                StarRadioMirrorRouter.JSDELIVR_BASE,
            ),
            StarRadioMirrorRouter.CATALOG_BASES,
        )
        assertEquals(StarRadioMirrorRouter.GH_PROXY_BASE, StarRadioMirrorRouter.catalogPreferredBase())
        assertFalse(
            "ghfast.top 对 raw.githubusercontent.com 曲库地址不稳定，不应进入目录同步线路",
            StarRadioMirrorRouter.CATALOG_BASES.any { it.contains("ghfast.top") },
        )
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
            "data/tracks.json",
            StarRadioMirrorRouter.extractRelativePath(
                StarRadioMirrorRouter.RAW_GITHUB_BASE + "data/tracks.json?_t=1",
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
        val catalog = (StarRadioMirrorRouter.RAW_GITHUB_BASE + "data/tracks.json?_t=9").toHttpUrl().toString()
        assertEquals("data/tracks.json", StarRadioMirrorRouter.extractRelativePath(catalog))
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
    fun catalogCandidatesIgnoreMediaPreferredCdnAndAlwaysStartWithRealtimeSources() {
        StarRadioMirrorRouter.markSuccess(StarRadioMirrorRouter.JSDELIVR_BASE)
        val official = StarRadioMirrorRouter.OFFICIAL_BASE + "data/tracks.json?_t=42"
        val candidates = StarRadioMirrorRouter.candidatesForUrl(official)
        assertEquals(StarRadioMirrorRouter.CATALOG_BASES.size, candidates.size)
        assertEquals(
            StarRadioMirrorRouter.GH_PROXY_BASE + "data/tracks.json?_t=42",
            candidates.first(),
        )
        assertEquals(
            StarRadioMirrorRouter.CATALOG_BASES.map { it + "data/tracks.json?_t=42" },
            candidates,
        )
        assertEquals(StarRadioMirrorRouter.JSDELIVR_BASE, StarRadioMirrorRouter.preferredBase())
    }

    @Test
    fun catalogRequestUrlAddsTimestampAndDoesNotRewriteMediaPreferredBase() {
        StarRadioMirrorRouter.markSuccess(StarRadioMirrorRouter.GCORE_BASE)
        val url = StarRadioMirrorRouter.catalogRequestUrl(1_700_000_000_123L)
        assertEquals(
            StarRadioMirrorRouter.GH_PROXY_BASE + "data/tracks.json?_t=1700000000123",
            url,
        )
        assertTrue(url.contains("_t=1700000000123"))
        assertEquals(
            StarRadioMirrorRouter.GCORE_BASE + "music/demo.mp3",
            StarRadioMirrorRouter.resolve("music/demo.mp3"),
        )
        assertEquals(
            StarRadioMirrorRouter.GCORE_BASE,
            StarRadioMirrorRouter.preferredBase(),
        )
    }

    @Test
    fun catalogFailoverCandidatesKeepCacheBustAndFallThroughJsDelivrLast() {
        val candidates = StarRadioMirrorRouter.catalogCandidates(99L)
        assertEquals(StarRadioMirrorRouter.GH_PROXY_BASE + "data/tracks.json?_t=99", candidates[0])
        assertEquals(StarRadioMirrorRouter.OFFICIAL_BASE + "data/tracks.json?_t=99", candidates[1])
        assertEquals(StarRadioMirrorRouter.RAW_GITHUB_BASE + "data/tracks.json?_t=99", candidates[2])
        assertEquals(StarRadioMirrorRouter.FASTLY_BASE + "data/tracks.json?_t=99", candidates[3])
        assertEquals(StarRadioMirrorRouter.JSDELIVR_BASE + "data/tracks.json?_t=99", candidates.last())
        assertTrue(candidates.all { it.contains("?_t=99") })
    }

    @Test
    fun resolveAndRewriteGithubIoUrlsOntoPreferredCdn() {
        val resolvedCover = StarRadioMirrorRouter.resolve("covers/demo.webp")
        assertEquals(StarRadioMirrorRouter.FASTLY_BASE + "covers/demo.webp", resolvedCover)

        val rewritten = resolveUrl("https://caomei3323886539-dev.github.io/Ayer-StarRadio/music/demo.mp3")
        assertEquals(StarRadioMirrorRouter.FASTLY_BASE + "music/demo.mp3", rewritten)

        StarRadioMirrorRouter.markSuccess(StarRadioMirrorRouter.GCORE_BASE)
        assertEquals(
            StarRadioMirrorRouter.GH_PROXY_BASE + "data/tracks.json",
            StarRadioMirrorRouter.resolve(StarRadioMirrorRouter.CATALOG_RELATIVE_PATH),
        )
        assertEquals(
            StarRadioMirrorRouter.GCORE_BASE + "covers/demo.webp",
            resolveUrl("/covers/demo.webp"),
        )
        assertEquals("content://media/1", resolveUrl("content://media/1"))
        assertEquals(
            StarRadioMirrorRouter.GH_PROXY_BASE + "data/tracks.json?_t=7",
            StarRadioMirrorRouter.rewriteToPreferred(
                StarRadioMirrorRouter.FASTLY_BASE + "data/tracks.json?_t=7",
            ),
        )
    }

    @Test
    fun mediaSuccessDoesNotChangeCatalogRouteAndCatalogDoesNotSlowMedia() {
        StarRadioMirrorRouter.markSuccess(StarRadioMirrorRouter.FASTLY_BASE)
        assertEquals(
            StarRadioMirrorRouter.GH_PROXY_BASE + "data/tracks.json",
            StarRadioMirrorRouter.resolve("data/tracks.json"),
        )

        // 曲库目录即使从 gh-proxy / Pages 取回，也不应改写媒体首选源。
        assertEquals(StarRadioMirrorRouter.FASTLY_BASE, StarRadioMirrorRouter.preferredBase())
        assertEquals(
            StarRadioMirrorRouter.FASTLY_BASE + "covers/demo.webp",
            StarRadioMirrorRouter.resolve("covers/demo.webp"),
        )
        assertEquals(
            StarRadioMirrorRouter.FASTLY_BASE + "music/demo.mp3",
            StarRadioMirrorRouter.candidatesForUrl(
                StarRadioMirrorRouter.OFFICIAL_BASE + "music/demo.mp3",
            ).first(),
        )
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
