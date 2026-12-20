package com.ayer.starradio.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LrcParserTest {

    private val realSample = """
        [ti:星明かりの約束]
        [ar:艾耶尔大陆]
        [00:13.65]ラララ……
        [00:13.65][tr]啦啦啦……

        [00:19.30]ラララ……
        [00:19.30][tr]啦啦啦……

        [00:35.00]夕暮れに染まる
        [00:35.00][tr]染上夕阳的色彩

        [00:40.71]小さな帰り道
        [00:40.71][tr]那条小小的归途

        [05:06.75]♪
    """.trimIndent()

    @Test
    fun parsesRealStarPromiseLyricsAndTranslations() {
        val lines = LrcParser.parse(realSample)
        assertEquals(5, lines.size)

        assertEquals(13_650L, lines[0].timeMs)
        assertEquals("ラララ……", lines[0].text)
        assertEquals("啦啦啦……", lines[0].translation)

        assertEquals(35_000L, lines[2].timeMs)
        assertEquals("夕暮れに染まる", lines[2].text)
        assertEquals("染上夕阳的色彩", lines[2].translation)

        assertEquals(306_750L, lines[4].timeMs)
        assertEquals("♪", lines[4].text)
        assertNull(lines[4].translation)
    }

    @Test
    fun currentIndexAdvancesMonotonically() {
        val lines = LrcParser.parse(realSample)
        assertEquals(-1, LrcParser.currentIndex(lines, 0L))
        assertEquals(-1, LrcParser.currentIndex(lines, 13_649L))
        assertEquals(0, LrcParser.currentIndex(lines, 13_650L))
        assertEquals(0, LrcParser.currentIndex(lines, 19_299L))
        assertEquals(1, LrcParser.currentIndex(lines, 19_300L))
        assertEquals(2, LrcParser.currentIndex(lines, 35_000L))
        assertEquals(2, LrcParser.currentIndex(lines, 40_709L))
        assertEquals(3, LrcParser.currentIndex(lines, 40_710L))
        assertEquals(4, LrcParser.currentIndex(lines, 306_750L))
        assertEquals(4, LrcParser.currentIndex(lines, 400_000L))

        // 连续播放时间点单调不减
        var prev = -1
        for (ms in 0L..320_000L step 150L) {
            val idx = LrcParser.currentIndex(lines, ms)
            assertTrue("index went backwards at ${ms}ms", idx >= prev)
            prev = idx
        }
    }

    @Test
    fun supportsMillisAndUnsortedTimestamps() {
        val raw = """
            [01:02.345]Line B
            [00:10]Line A
            [00:10][tr]行A
        """.trimIndent()
        val lines = LrcParser.parse(raw)
        assertEquals(2, lines.size)
        assertEquals(10_000L, lines[0].timeMs)
        assertEquals("Line A", lines[0].text)
        assertEquals("行A", lines[0].translation)
        assertEquals(62_345L, lines[1].timeMs)
        assertEquals("Line B", lines[1].text)
    }

    @Test
    fun supportsOffsetMultiTimestampAndVisualLead() {
        val raw = """
            [offset:200]
            [00:10.00][00:30.00]Chorus
        """.trimIndent()
        val lines = LrcParser.parse(raw)
        assertEquals(2, lines.size)
        assertEquals(9_800L, lines[0].timeMs)
        assertEquals(29_800L, lines[1].timeMs)

        // +250ms 视觉提前量：在 00:34.76 时即高亮 00:35.00 的句子
        val star = LrcParser.parse(realSample)
        assertEquals(2, LrcParser.currentIndex(star, 34_760L + 250L))
    }

    @Test fun `positive per-track lyricOffsetMs advances late LRC timestamps`() {
        val lines = LrcParser.parse("[00:19.30]ラララ……\n[00:35.00]夕暮れに染まる / 染上夕阳的色彩\n[00:40.71]小さな帰り道 / 那条小小的归途")
        val posMs = 31_500L
        assertEquals(0, LrcParser.currentIndex(lines, posMs + 250L))
        assertEquals(1, LrcParser.currentIndex(lines, posMs + 250L + 3_500L))
    }
}
