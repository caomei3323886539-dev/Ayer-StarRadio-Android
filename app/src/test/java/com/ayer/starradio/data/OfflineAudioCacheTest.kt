package com.ayer.starradio.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class OfflineAudioCacheTest {

    @Test fun `safeTrackKey strips unsafe path characters`() {
        assertEquals("1075ad6c-ceee-4682-88f9-a7fedf368ea8", OfflineAudioCacheManager.safeTrackKey("1075ad6c-ceee-4682-88f9-a7fedf368ea8"))
        assertEquals("local_42_song", OfflineAudioCacheManager.safeTrackKey("local:42/song"))
        assertEquals("track", OfflineAudioCacheManager.safeTrackKey("   "))
    }

    @Test fun `extensionFor extracts from URL or falls back to MIME`() {
        assertEquals("mp3", OfflineAudioCacheManager.extensionFor("https://example.com/music/test.mp3?v=2", null))
        assertEquals("wav", OfflineAudioCacheManager.extensionFor("https://example.com/music/demo.WAV#hash", "audio/mpeg"))
        assertEquals("flac", OfflineAudioCacheManager.extensionFor("https://example.com/stream/42", "audio/flac"))
        assertEquals("m4a", OfflineAudioCacheManager.extensionFor("https://example.com/stream/42", "audio/mp4"))
        assertEquals("mp3", OfflineAudioCacheManager.extensionFor("https://example.com/stream/42", null))
    }

    @Test fun `targetFile builds deterministic file under audio_cache`() {
        val dir = File("/tmp/audio_cache")
        val f = OfflineAudioCacheManager.targetFile(
            cacheDir = dir,
            trackId = "3d98c8d2-988f-43c3-afb2-98e85ff8257b",
            audioUrl = "https://caomei3323886539-dev.github.io/Ayer-StarRadio/music/3d98c8d2-988f-43c3-afb2-98e85ff8257b.wav",
            mime = "audio/wav",
        )
        assertEquals("3d98c8d2-988f-43c3-afb2-98e85ff8257b.wav", f.name)
    }
}
