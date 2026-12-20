package com.ayer.starradio.ui

import com.ayer.starradio.data.LyricLine
import com.ayer.starradio.data.LyricsSource
import com.ayer.starradio.data.Track
import com.ayer.starradio.ui.components.LyricShareFormatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LyricShareCardTest {

    private val track = Track(
        id = "t", title = "星明かりの約束", artist = "艾耶尔大陆", album = "", audioUrl = "",
        coverUrl = null, lyrics = LyricsSource.None, publishedAt = null, updatedAt = null,
        audioBytes = null, audioMime = null,
    )
    private val lines = listOf(
        LyricLine(0, "ひとつめ", "第一句"),
        LyricLine(1000, "ふたつめ", null),
        LyricLine(2000, "みっつめ", "第三句"),
        LyricLine(3000, "よっつめ", "第四句"),
        LyricLine(4000, "いつつめ", "第五句"),
    )

    @Test
    fun selectionLimitedToFourLinesAndOrdered() {
        var sel = emptySet<Int>()
        listOf(3, 0, 4, 1, 2).forEach { sel = LyricShareFormatter.toggleSelection(sel, it, lines.size) }
        assertEquals(4, sel.size)
        assertEquals(listOf(0, 1, 3, 4), sel.toList())
        sel = LyricShareFormatter.toggleSelection(sel, 3, lines.size)
        assertEquals(listOf(0, 1, 4), sel.toList())
        assertEquals(sel, LyricShareFormatter.toggleSelection(sel, 99, lines.size))
    }

    @Test
    fun defaultSelectionStartsAtCurrentLine() {
        assertEquals(setOf(2, 3), LyricShareFormatter.defaultSelection(lines, 2))
        assertEquals(setOf(4), LyricShareFormatter.defaultSelection(lines, 4))
        assertTrue(LyricShareFormatter.defaultSelection(emptyList(), 0).isEmpty())
    }

    @Test
    fun formatsBilingualText() {
        val text = LyricShareFormatter.formatShareText(track, LyricShareFormatter.selectedLines(lines, setOf(1, 0)))
        val expected = "ひとつめ\n第一句\nふたつめ\n\n—— 星明かりの約束 · 艾耶尔大陆\n星音电台 · Ayer StarRadio"
        assertEquals(expected, text)
    }
}
