package com.ayer.starradio.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibrarySortAndNewTracksTest {

    private fun track(id: String, title: String, artist: String, duration: Long? = null) = Track(
        id = id, title = title, artist = artist, album = "", audioUrl = "https://x/$id.mp3",
        coverUrl = null, lyrics = LyricsSource.None, publishedAt = null, updatedAt = null,
        audioBytes = null, audioMime = null, durationMs = duration,
    )

    private val tracks = listOf(
        track("1", "Starlight", "Beta", 200_000),
        track("2", "apple", "Alpha", 90_000),
        track("3", "Moon", "Beta", null),
        track("4", "Blue", "Alpha", 150_000),
    )

    @Test
    fun defaultKeepsOrder() {
        assertEquals(tracks, LibrarySorter.sort(tracks, LibrarySortOrder.DEFAULT))
    }

    @Test
    fun titleSortIsCaseInsensitive() {
        assertEquals(listOf("2", "4", "3", "1"), LibrarySorter.sort(tracks, LibrarySortOrder.TITLE).map { it.id })
    }

    @Test
    fun artistSortThenTitle() {
        assertEquals(listOf("2", "4", "3", "1"), LibrarySorter.sort(tracks, LibrarySortOrder.ARTIST).map { it.id })
    }

    @Test
    fun durationSortPutsUnknownLast() {
        assertEquals(listOf("2", "4", "1", "3"), LibrarySorter.sort(tracks, LibrarySortOrder.DURATION).map { it.id })
        val withLookup = LibrarySorter.sort(tracks, LibrarySortOrder.DURATION) { if (it.id == "3") 10_000L else it.durationMs ?: 0L }
        assertEquals(listOf("3", "2", "4", "1"), withLookup.map { it.id })
    }

    @Test
    fun sortOrderFallsBackToDefault() {
        assertEquals(LibrarySortOrder.DEFAULT, LibrarySortOrder.fromName(null))
        assertEquals(LibrarySortOrder.DEFAULT, LibrarySortOrder.fromName("bogus"))
        assertEquals(LibrarySortOrder.ARTIST, LibrarySortOrder.fromName("ARTIST"))
    }

    @Test
    fun firstInitIsSilent() {
        val diff = NewTrackDetector.diff(null, emptySet(), listOf("a", "b", "c"))
        assertTrue(diff.initialized)
        assertTrue(diff.newIds.isEmpty())
        assertEquals(setOf("a", "b", "c"), diff.knownIds)
    }

    @Test
    fun detectsNewTracksAndKeepsPendingUntilDismissed() {
        val first = NewTrackDetector.diff(setOf("a", "b"), emptySet(), listOf("a", "b", "c"))
        assertFalse(first.initialized)
        assertEquals(setOf("c"), first.newIds)
        assertEquals(setOf("a", "b", "c"), first.knownIds)
        // 下一次同步没有新增，但尚未点击消除，提示仍保留
        val second = NewTrackDetector.diff(first.knownIds, first.newIds, listOf("a", "b", "c", "d"))
        assertEquals(setOf("c", "d"), second.newIds)
        // 已下架的待提示曲目会被移除
        val removed = NewTrackDetector.diff(second.knownIds, second.newIds, listOf("a", "b"))
        assertTrue(removed.newIds.isEmpty())
    }

    @Test
    fun emptyCatalogDoesNotChangeState() {
        val diff = NewTrackDetector.diff(null, emptySet(), emptyList())
        assertFalse(diff.initialized)
        assertTrue(diff.knownIds.isEmpty())
    }
}
