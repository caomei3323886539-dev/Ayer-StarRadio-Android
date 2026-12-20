package com.ayer.starradio.playback

/**
 * 播放缓冲 / 流式缓存常量。抽成纯 Kotlin，便于 JVM 单测核对，避免 stutter 回归。
 */
object PlaybackStreamingConfig {
    const val CACHE_DIR_NAME = "exo_audio_cache"
    const val CACHE_MAX_BYTES = 300L * 1024L * 1024L

    const val MIN_BUFFER_MS = 60_000
    const val MAX_BUFFER_MS = 120_000
    const val BUFFER_FOR_PLAYBACK_MS = 5_000
    const val BUFFER_FOR_PLAYBACK_AFTER_REBUFFER_MS = 10_000
    const val PRIORITIZE_TIME_OVER_SIZE_THRESHOLDS = true

    const val MIN_LOADABLE_RETRY_COUNT = 5

    const val CONNECT_TIMEOUT_SECONDS = 15L
    const val READ_TIMEOUT_SECONDS = 30L
    const val RETRY_ON_CONNECTION_FAILURE = true
}
