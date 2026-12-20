package com.ayer.starradio.playback

/** 睡眠定时选项。 */
enum class SleepTimerOption(val label: String, val minutes: Int?) {
    MIN_15("15 分钟", 15),
    MIN_30("30 分钟", 30),
    MIN_60("60 分钟", 60),
    END_OF_TRACK("播完当前歌曲后停止", null),
    OFF("关闭定时", null),
}

enum class SleepTimerMode { OFF, COUNTDOWN, END_OF_TRACK }

/** 睡眠定时状态（纯数据，便于单元测试）。 */
data class SleepTimerState(
    val mode: SleepTimerMode = SleepTimerMode.OFF,
    /** 倒计时结束的时间点（elapsedRealtime 毫秒） */
    val endAtElapsedMs: Long = 0L,
    /** 倒计时总时长 */
    val totalMs: Long = 0L,
    /** 「播完当前歌曲后停止」所绑定的曲目 */
    val boundTrackId: String? = null,
) {
    val isActive: Boolean get() = mode != SleepTimerMode.OFF

    fun remainingMs(nowElapsedMs: Long): Long = when (mode) {
        SleepTimerMode.COUNTDOWN -> (endAtElapsedMs - nowElapsedMs).coerceAtLeast(0L)
        else -> 0L
    }

    fun isExpired(nowElapsedMs: Long): Boolean =
        mode == SleepTimerMode.COUNTDOWN && nowElapsedMs >= endAtElapsedMs

    companion object {
        fun start(option: SleepTimerOption, nowElapsedMs: Long, currentTrackId: String?): SleepTimerState = when (option) {
            SleepTimerOption.MIN_15, SleepTimerOption.MIN_30, SleepTimerOption.MIN_60 -> {
                val total = option.minutes!! * 60_000L
                SleepTimerState(SleepTimerMode.COUNTDOWN, nowElapsedMs + total, total, null)
            }
            SleepTimerOption.END_OF_TRACK -> SleepTimerState(SleepTimerMode.END_OF_TRACK, 0L, 0L, currentTrackId)
            SleepTimerOption.OFF -> SleepTimerState()
        }

        /** mm:ss 或 h:mm:ss */
        fun formatRemaining(ms: Long): String {
            val totalSec = (ms + 999L) / 1000L
            val h = totalSec / 3600
            val m = (totalSec % 3600) / 60
            val s = totalSec % 60
            fun two(v: Long) = if (v < 10) "0" + v else v.toString()
            return if (h > 0) h.toString() + ":" + two(m) + ":" + two(s) else two(m) + ":" + two(s)
        }

        fun describe(state: SleepTimerState, nowElapsedMs: Long): String? = when (state.mode) {
            SleepTimerMode.OFF -> null
            SleepTimerMode.END_OF_TRACK -> "本曲结束后停止"
            SleepTimerMode.COUNTDOWN -> "睡眠定时 " + formatRemaining(state.remainingMs(nowElapsedMs))
        }
    }
}
