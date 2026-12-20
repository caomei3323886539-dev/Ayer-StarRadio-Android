package com.ayer.starradio.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaylistBackupTest {

    @Test fun `roundtrip encode and decode preserves favorites recent plays and playlists`() {
        val prefs = UserPreferences(
            favoriteIds = linkedSetOf("track-1", "track-2"),
            history = listOf(
                HistoryEntry("track-3", 1_700_000_002_000L),
                HistoryEntry("track-1", 1_700_000_001_000L),
            ),
            playlists = listOf(
                UserPlaylist(
                    id = "pl-star01",
                    name = "星界夜航",
                    trackIds = listOf("track-1", "track-3"),
                    createdAtMs = 1_700_000_000_000L,
                    updatedAtMs = 1_700_000_005_000L,
                ),
            ),
        )

        val json = BackupCodec.encode(prefs, exportedAtIso = "2026-12-20T02:00:00Z")
        assertTrue(json.contains("\"schema_version\": 1"))
        assertTrue(json.contains("\"exported_at\": \"2026-12-20T02:00:00Z\""))

        val decoded = BackupCodec.decode(json)
        assertFalse(decoded.isEmpty)
        assertEquals(listOf("track-1", "track-2"), decoded.favorites)
        assertEquals(listOf("track-3", "track-1"), decoded.recentPlays)
        assertEquals(1, decoded.playlists.size)
        assertEquals("pl-star01", decoded.playlists[0].id)
        assertEquals("星界夜航", decoded.playlists[0].name)
        assertEquals(listOf("track-1", "track-3"), decoded.playlists[0].trackIds)
        assertEquals(1_700_000_000_000L, decoded.playlists[0].createdAtMs)
        assertEquals(1_700_000_005_000L, decoded.playlists[0].updatedAtMs)
    }

    @Test fun `decode tolerates web player backup schema variants and BOM`() {
        val webJson = "\uFEFF" + """
            {
              "data": {
                "favoriteIds": ["a1", "a2", "a1"],
                "history": [{"trackId": "h1"}, {"track_id": "h2"}],
                "customPlaylists": [
                  {
                    "title": "清晨歌单",
                    "tracks": ["a1", {"id": "h2"}],
                    "created_at": "2026-12-10T08:00:00Z"
                  }
                ]
              }
            }
        """.trimIndent()

        val decoded = BackupCodec.decode(webJson, nowMs = 1_765_000_000_000L)
        assertEquals(listOf("a1", "a2"), decoded.favorites)
        assertEquals(listOf("h1", "h2"), decoded.recentPlays)
        assertEquals(1, decoded.playlists.size)
        assertEquals("清晨歌单", decoded.playlists[0].name)
        assertEquals(listOf("a1", "h2"), decoded.playlists[0].trackIds)
        assertTrue(decoded.playlists[0].id.startsWith("pl-"))
    }

    @Test fun `decode handles empty object cleanly`() {
        val decoded = BackupCodec.decode("{}")
        assertTrue(decoded.isEmpty)
    }
}
