package com.ayer.starradio.data

/**
 * LRC 解析器，支持线上真实格式：
 *   [00:13.65]ラララ……
 *   [00:13.65][tr]啦啦啦……      ← 同一时间戳的中文翻译行
 * 也兼容 [mm:ss]、[mm:ss.xxx]、一行多个时间标签、[offset:] 等标准写法。
 */
object LrcParser {
    private val timeTag = Regex("""\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""")
    private val offsetTag = Regex("""\[offset:\s*([+-]?\d+)\s*]""", RegexOption.IGNORE_CASE)
    private val translationTag = Regex("""^\[(tr|zh|cn|trans|translation)]\s*""", RegexOption.IGNORE_CASE)
    private val metaTag = Regex("""^\[[a-zA-Z#]+:.*]$""")

    fun parse(raw: String?): List<LyricLine> {
        if (raw.isNullOrBlank()) return emptyList()
        val offset = offsetTag.find(raw)?.groupValues?.get(1)?.toLongOrNull() ?: 0L
        val originals = LinkedHashMap<Long, StringBuilder>()
        val translations = HashMap<Long, StringBuilder>()

        raw.lineSequence().forEach { rawLine ->
            val line = rawLine.trim().removePrefix("\uFEFF")
            if (line.isEmpty() || metaTag.matches(line)) return@forEach
            val tags = timeTag.findAll(line).toList()
            if (tags.isEmpty()) return@forEach
            // 只取行首连续的时间标签
            var cursor = 0
            val leading = mutableListOf<MatchResult>()
            for (m in tags) {
                if (m.range.first != cursor) break
                leading += m
                cursor = m.range.last + 1
            }
            if (leading.isEmpty()) return@forEach
            var text = line.substring(cursor).trim()
            val isTranslation = translationTag.containsMatchIn(text)
            if (isTranslation) text = text.replaceFirst(translationTag, "").trim()
            if (text.isEmpty()) return@forEach
            leading.forEach { m ->
                val t = toMs(m) - offset
                val map = if (isTranslation) translations else originals
                val sb = map.getOrPut(t) { StringBuilder() }
                if (sb.isNotEmpty()) sb.append('\n')
                sb.append(text)
            }
        }

        val times = (originals.keys + translations.keys).toSortedSet()
        return times.map { t ->
            LyricLine(
                timeMs = t.coerceAtLeast(0L),
                text = originals[t]?.toString() ?: "",
                translation = translations[t]?.toString(),
            )
        }.filter { it.text.isNotBlank() || !it.translation.isNullOrBlank() }
    }

    /** 判断字符串是否像 LRC（至少含一个时间标签）。 */
    fun looksLikeLrc(s: String): Boolean = timeTag.containsMatchIn(s)

    private fun toMs(m: MatchResult): Long {
        val min = m.groupValues[1].toLong()
        val sec = m.groupValues[2].toLong()
        val frac = m.groupValues[3]
        val fracMs = when (frac.length) {
            0 -> 0L
            1 -> frac.toLong() * 100
            2 -> frac.toLong() * 10
            else -> frac.take(3).toLong()
        }
        return min * 60_000 + sec * 1_000 + fracMs
    }

    /** 返回当前播放位置对应的歌词行下标，没有则返回 -1。 */
    fun currentIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var lo = 0
        var hi = lines.size - 1
        var ans = -1
        while (lo <= hi) {
            val mid = (lo + hi) ushr 1
            if (lines[mid].timeMs <= positionMs) { ans = mid; lo = mid + 1 } else hi = mid - 1
        }
        return ans
    }
}
