package com.ayer.starradio.playback

/** 播放倍速档位。 */
enum class PlaybackSpeed(val value: Float, val label: String) {
    X075(0.75f, "0.75x"),
    X100(1.0f, "1.0x"),
    X125(1.25f, "1.25x"),
    X150(1.5f, "1.5x");

    companion object {
        fun fromName(name: String?): PlaybackSpeed = entries.firstOrNull { it.name == name } ?: X100
    }
}

/**
 * 轻度音效预设。曲线以 5 段标准频率（60 / 230 / 910 / 3600 / 14000 Hz）的增益（dB）描述，
 * 实际设备频段数不同时按对数频率插值映射。
 */
enum class AudioPreset(val label: String, val description: String, val gainsDb: FloatArray) {
    STANDARD("原声标准", "保持原始音色", floatArrayOf(0f, 0f, 0f, 0f, 0f)),
    VOCAL("清澈人声", "轻提中高频，人声更通透", floatArrayOf(-1.5f, -0.5f, 2.5f, 3f, 1.5f)),
    NIGHT_BASS("深夜柔和低音", "温和增强低频，收敛高频", floatArrayOf(4f, 2.5f, 0f, -1f, -2f)),
    CONCERT("星穹空间", "低频与高频两端轻扬，更开阔", floatArrayOf(3f, 1f, -1f, 1.5f, 3.5f));

    companion object {
        fun fromName(name: String?): AudioPreset = entries.firstOrNull { it.name == name } ?: STANDARD
        val REFERENCE_FREQS_HZ = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)
    }

    /** 将预设曲线映射到设备实际中心频率（Hz），返回 dB。 */
    fun gainForFrequency(freqHz: Float): Float {
        val ref = REFERENCE_FREQS_HZ
        if (freqHz <= ref.first()) return gainsDb.first()
        if (freqHz >= ref.last()) return gainsDb.last()
        val x = kotlin.math.ln(freqHz.toDouble())
        for (i in 0 until ref.size - 1) {
            if (freqHz <= ref[i + 1]) {
                val x0 = kotlin.math.ln(ref[i].toDouble())
                val x1 = kotlin.math.ln(ref[i + 1].toDouble())
                val t = ((x - x0) / (x1 - x0)).toFloat()
                return gainsDb[i] + (gainsDb[i + 1] - gainsDb[i]) * t
            }
        }
        return gainsDb.last()
    }
}
