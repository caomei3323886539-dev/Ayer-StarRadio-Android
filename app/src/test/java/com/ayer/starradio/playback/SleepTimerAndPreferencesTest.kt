package com.ayer.starradio.playback

import com.ayer.starradio.data.LyricFontSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SleepTimerAndPreferencesTest {

    @Test
    fun countdownExpiresAtEnd() {
        val st = SleepTimerState.start(SleepTimerOption.MIN_15, 1_000L, "t")
        assertEquals(SleepTimerMode.COUNTDOWN, st.mode)
        assertEquals(15 * 60_000L, st.remainingMs(1_000L))
        assertEquals(60_000L, st.remainingMs(1_000L + 14 * 60_000L))
        assertFalse(st.isExpired(1_000L + 14 * 60_000L))
        assertTrue(st.isExpired(1_000L + 15 * 60_000L))
        assertEquals(0L, st.remainingMs(9_999_999L))
    }

    @Test
    fun endOfTrackBindsCurrentTrackAndOffClears() {
        val end = SleepTimerState.start(SleepTimerOption.END_OF_TRACK, 0L, "song")
        assertEquals(SleepTimerMode.END_OF_TRACK, end.mode)
        assertEquals("song", end.boundTrackId)
        assertEquals("本曲结束后停止", SleepTimerState.describe(end, 0L))
        val off = SleepTimerState.start(SleepTimerOption.OFF, 0L, "song")
        assertFalse(off.isActive)
        assertNull(SleepTimerState.describe(off, 0L))
    }

    @Test
    fun formatsRemaining() {
        assertEquals("15:00", SleepTimerState.formatRemaining(15 * 60_000L))
        assertEquals("00:01", SleepTimerState.formatRemaining(1L))
        assertEquals("01:00", SleepTimerState.formatRemaining(60_000L))
        assertEquals("1:00:00", SleepTimerState.formatRemaining(3_600_000L))
        val st = SleepTimerState.start(SleepTimerOption.MIN_30, 0L, null)
        assertEquals("睡眠定时 30:00", SleepTimerState.describe(st, 0L))
    }

    @Test
    fun preferenceEnumsFallBackToDefaults() {
        assertEquals(PlaybackSpeed.X100, PlaybackSpeed.fromName(null))
        assertEquals(PlaybackSpeed.X150, PlaybackSpeed.fromName("X150"))
        assertEquals(AudioPreset.STANDARD, AudioPreset.fromName("??"))
        assertEquals(AudioPreset.VOCAL, AudioPreset.fromName("VOCAL"))
        assertEquals(LyricFontSize.STANDARD, LyricFontSize.fromName(null))
        assertEquals(LyricFontSize.SMALL, LyricFontSize.LARGE.next())
        assertEquals(LyricFontSize.STANDARD, LyricFontSize.SMALL.next())
    }

    @Test
    fun presetCurvesMapToDeviceFrequencies() {
        assertEquals(0f, AudioPreset.STANDARD.gainForFrequency(1000f), 0.001f)
        assertEquals(4f, AudioPreset.NIGHT_BASS.gainForFrequency(30f), 0.001f)
        assertEquals(-2f, AudioPreset.NIGHT_BASS.gainForFrequency(20000f), 0.001f)
        val mid = AudioPreset.VOCAL.gainForFrequency(910f)
        assertEquals(2.5f, mid, 0.001f)
    }
}
