package com.ayer.starradio.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackStreamingConfigTest {

    @Test
    fun bufferDurationsMatchStreamingUpgrade() {
        assertEquals(60_000, PlaybackStreamingConfig.MIN_BUFFER_MS)
        assertEquals(120_000, PlaybackStreamingConfig.MAX_BUFFER_MS)
        assertEquals(5_000, PlaybackStreamingConfig.BUFFER_FOR_PLAYBACK_MS)
        assertEquals(10_000, PlaybackStreamingConfig.BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS)
        assertTrue(PlaybackStreamingConfig.PRIORITIZE_TIME_OVER_SIZE_THRESHOLDS)
        assertTrue(PlaybackStreamingConfig.MAX_BUFFER_MS >= PlaybackStreamingConfig.MIN_BUFFER_MS)
        assertTrue(PlaybackStreamingConfig.MIN_BUFFER_MS >= PlaybackStreamingConfig.BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS)
        assertTrue(PlaybackStreamingConfig.BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS >= PlaybackStreamingConfig.BUFFER_FOR_PLAYBACK_MS)
    }

    @Test
    fun cacheRetryAndTimeoutsMatchStreamingUpgrade() {
        assertEquals("exo_audio_cache", PlaybackStreamingConfig.CACHE_DIR_NAME)
        assertEquals(300L * 1024L * 1024L, PlaybackStreamingConfig.CACHE_MAX_BYTES)
        assertEquals(5, PlaybackStreamingConfig.MIN_LOADABLE_RETRY_COUNT)
        assertEquals(15L, PlaybackStreamingConfig.CONNECT_TIMEOUT_SECONDS)
        assertEquals(30L, PlaybackStreamingConfig.READ_TIMEOUT_SECONDS)
        assertTrue(PlaybackStreamingConfig.RETRY_ON_CONNECTION_FAILURE)
    }
}
