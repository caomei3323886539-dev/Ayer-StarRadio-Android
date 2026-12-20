package com.ayer.starradio.playback

import android.media.audiofx.Equalizer
import android.util.Log
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 轻度音效预设管理：通过 Android [Equalizer] 安全绑定 ExoPlayer 的 audioSessionId。
 * 任何设备不支持、权限受限或会话无效的情况都会被捕获并安全降级（直通原声），绝不崩溃。
 * 由播放服务在主进程内绑定；UI 通过 [setPreset] 切换并即时生效。
 */
object AudioEffectsManager {
    private const val TAG = "AudioEffectsManager"

    private var equalizer: Equalizer? = null
    private var boundSessionId: Int = 0

    @Volatile
    private var desiredPreset: AudioPreset = AudioPreset.STANDARD

    private val _supported = MutableStateFlow<Boolean?>(null)
    /** null = 尚未尝试绑定；true = 均衡器可用；false = 设备不支持，已降级为原声 */
    val supported: StateFlow<Boolean?> = _supported.asStateFlow()

    val currentPreset: AudioPreset get() = desiredPreset

    @Synchronized
    fun attach(sessionId: Int) {
        if (sessionId <= 0) return
        if (equalizer != null && boundSessionId == sessionId) {
            applyLocked(desiredPreset)
            return
        }
        releaseLocked()
        try {
            val eq = Equalizer(0, sessionId)
            equalizer = eq
            boundSessionId = sessionId
            _supported.value = true
            applyLocked(desiredPreset)
        } catch (t: Throwable) {
            Log.w(TAG, "Equalizer unavailable, fallback to original sound", t)
            equalizer = null
            boundSessionId = 0
            _supported.value = false
        }
    }

    @Synchronized
    fun setPreset(preset: AudioPreset) {
        desiredPreset = preset
        applyLocked(preset)
    }

    @Synchronized
    fun release() {
        releaseLocked()
    }

    private fun releaseLocked() {
        try {
            equalizer?.release()
        } catch (_: Throwable) {
        }
        equalizer = null
        boundSessionId = 0
    }

    private fun applyLocked(preset: AudioPreset) {
        val eq = equalizer ?: return
        try {
            if (preset == AudioPreset.STANDARD) {
                // 原声：关闭均衡器，完全直通
                eq.enabled = false
                return
            }
            val bands = eq.numberOfBands.toInt()
            val range = eq.bandLevelRange
            val minLevel = range[0].toInt()
            val maxLevel = range[1].toInt()
            for (b in 0 until bands) {
                val centerHz = eq.getCenterFreq(b.toShort()) / 1000f
                val millibels = (preset.gainForFrequency(centerHz) * 100f).toInt().coerceIn(minLevel, maxLevel)
                eq.setBandLevel(b.toShort(), millibels.toShort())
            }
            eq.enabled = true
        } catch (t: Throwable) {
            Log.w(TAG, "Failed to apply preset " + preset.name + ", fallback", t)
            runCatching { eq.enabled = false }
            _supported.value = false
        }
    }
}
