package com.ayer.starradio.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogFreshnessTest {

    private fun track(id: String) = Track(
        id = id,
        title = id,
        artist = "艾耶尔大陆",
        album = "",
        audioUrl = "https://example.com/$id.mp3",
        coverUrl = null,
        lyrics = LyricsSource.None,
        publishedAt = null,
        updatedAt = null,
        audioBytes = null,
        audioMime = null,
    )

    private fun catalog(generatedAt: String?, vararg ids: String) = Catalog(
        schemaVersion = 1,
        generatedAt = generatedAt,
        tracks = ids.map(::track),
    )

    @Test
    fun remoteOlderGeneratedAtIsRejectedEvenIfCdnStillServesFewerTracks() {
        val local = catalog("2026-12-27T10:03:01.402Z", "a", "b", "c")
        val stale = catalog("2026-12-20T08:02:29.934Z", "a", "b")
        assertTrue(CatalogFreshness.isRemoteOlder(local, stale))
    }

    @Test
    fun remoteNewerOrSameCatalogIsAccepted() {
        val local = catalog("2026-12-20T08:02:29.934Z", "a", "b")
        val newer = catalog("2026-12-27T10:03:01.402Z", "a", "b", "c")
        val same = catalog("2026-12-20T08:02:29.934Z", "a", "b")
        assertFalse(CatalogFreshness.isRemoteOlder(local, newer))
        assertFalse(CatalogFreshness.isRemoteOlder(local, same))
        assertFalse(CatalogFreshness.isRemoteOlder(null, newer))
    }

    @Test
    fun missingGeneratedAtFallsBackToTrackCount() {
        val local = catalog(null, "a", "b", "c")
        assertTrue(CatalogFreshness.isRemoteOlder(local, catalog(null, "a", "b")))
        assertFalse(CatalogFreshness.isRemoteOlder(local, catalog(null, "a", "b", "c")))
        assertFalse(CatalogFreshness.isRemoteOlder(local, catalog(null, "a", "b", "c", "d")))
    }

    @Test
    fun successMessagesDistinguishAddedUnchangedAndUpdatedCatalogs() {
        val previous = catalog("2026-12-20T08:02:29.934Z", "a", "b")
        val added = CatalogFreshness.successResult(
            previous,
            catalog("2026-12-27T10:03:01.402Z", "a", "b", "c"),
        )
        assertEquals(1, added.addedCount)
        assertEquals("曲库已同步，新增 1 首（共 3 首）", added.message)

        val unchanged = CatalogFreshness.successResult(
            previous,
            catalog("2026-12-20T08:02:29.934Z", "a", "b"),
        )
        assertTrue(unchanged.unchanged)
        assertEquals("曲库已是最新（2 首）", unchanged.message)

        val updated = CatalogFreshness.successResult(
            previous,
            catalog("2026-12-27T10:03:01.402Z", "a", "b"),
        )
        assertFalse(updated.unchanged)
        assertEquals("曲库已同步，内容已更新（2 首）", updated.message)
    }
}
