package com.ayer.starradio.data

import java.text.Collator
import java.util.Locale

/** 资料库排序方式（持久化到 DataStore）。 */
enum class LibrarySortOrder(val label: String) {
    DEFAULT("默认"),
    TITLE("歌名 A–Z"),
    ARTIST("歌手"),
    DURATION("时长");

    companion object {
        fun fromName(name: String?): LibrarySortOrder =
            entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

object LibrarySorter {
    private fun collator(): Collator = Collator.getInstance(Locale.CHINA)

    /**
     * 按指定方式重排曲目。
     * - DEFAULT：保持原顺序；
     * - TITLE / ARTIST：按中文本地化排序规则（忽略大小写），同值时保持原顺序（稳定排序）；
     * - DURATION：按时长升序；时长未知（<=0）的曲目排在最后并保持原顺序。
     */
    fun sort(
        tracks: List<Track>,
        order: LibrarySortOrder,
        durationOf: (Track) -> Long = { it.durationMs ?: 0L },
    ): List<Track> = when (order) {
        LibrarySortOrder.DEFAULT -> tracks
        LibrarySortOrder.TITLE -> {
            val c = collator()
            tracks.sortedWith { a, b -> c.compare(a.title.trim(), b.title.trim()) }
        }
        LibrarySortOrder.ARTIST -> {
            val c = collator()
            tracks.sortedWith { a, b ->
                val r = c.compare(a.artist.trim(), b.artist.trim())
                if (r != 0) r else c.compare(a.title.trim(), b.title.trim())
            }
        }
        LibrarySortOrder.DURATION -> tracks.sortedWith(
            compareBy<Track> { durationOf(it).let { d -> if (d > 0L) 0 else 1 } }
                .thenBy { durationOf(it).takeIf { d -> d > 0L } ?: 0L },
        )
    }
}

/** 新歌上架检测结果。 */
data class NewTrackDiff(
    /** 需要写入 DataStore 的已知 track_id 集合 */
    val knownIds: Set<String>,
    /** 本次需要提示的新曲目 ID（已排除提示过的） */
    val newIds: Set<String>,
    /** 是否为首次初始化（静默写入，不提示） */
    val initialized: Boolean,
)

object NewTrackDetector {
    /**
     * @param storedKnown 已保存的 known_track_ids；null 表示从未初始化
     * @param storedNotified 已经提示过、尚未被用户点击消除的新曲目 ID
     * @param currentIds 本次同步得到的线上 track_id
     */
    fun diff(
        storedKnown: Set<String>?,
        storedNotified: Set<String>,
        currentIds: Collection<String>,
    ): NewTrackDiff {
        val current = currentIds.filter { it.isNotBlank() }.toSet()
        if (current.isEmpty()) {
            // 没有拿到曲目（例如同步失败），不改变任何状态
            return NewTrackDiff(storedKnown.orEmpty(), storedNotified, initialized = false)
        }
        if (storedKnown == null) {
            return NewTrackDiff(current, emptySet(), initialized = true)
        }
        val fresh = current - storedKnown
        // 仍在提示中的曲目：只保留仍存在于线上的
        val stillPending = storedNotified intersect current
        return NewTrackDiff(
            knownIds = storedKnown + fresh,
            newIds = stillPending + fresh,
            initialized = false,
        )
    }
}
