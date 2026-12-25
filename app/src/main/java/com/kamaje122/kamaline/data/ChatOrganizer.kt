package com.kamaje122.kamaline.data

import com.kamaje122.kamaline.parser.MessageFilter
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

data class ChatRow(
    val chat: ChatEntity,
    val available: Boolean,
    val folderColor: Int = 0,
    val birthday: Boolean = false,
    val dueToday: Boolean = false,
    val stale: Boolean = false,
    /** 同名的候選人（超過一個才有意義） */
    val candidates: Int = 1,
    /** 名稱和別人一樣，畫面上要多顯示辨認線索 */
    val sameName: Boolean = false,
)

/** 主畫面上方的篩選。 */
sealed interface Filter {
    data object All : Filter
    data object Waiting : Filter
    data object Lost : Filter
    data object Stale : Filter
    data object Today : Filter
    data object Archived : Filter
    data class Folder(val name: String) : Filter
}

/** 決定「哪些聊天室要顯示、怎麼排」。純函式，不碰 Android。 */
object ChatOrganizer {

    fun arrange(
        chats: List<ChatEntity>, available: Set<String>, s: AppSettings, filter: Filter = Filter.All, query: String = "",
        now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault(), candidates: Map<String, Int> = emptyMap(),
    ): List<ChatRow> {
        val time = Instant.ofEpochMilli(now).atZone(zone).toLocalDateTime()
        val dup = chats.groupingBy { it.shownName }.eachCount()
        val rows = chats.filter { s.includeGroups || !it.isGroup }.map { row(it, available, s, now, time, zone, candidates[it.key] ?: 1).copy(sameName = (dup[it.shownName] ?: 0) > 1) }
        val q = MessageFilter.fold(query)
        val shown = if (q.isNotEmpty()) rows.filter { matches(it.chat, q) } else rows.filter { visible(it, s, filter, time) }
        return sort(shown, s, time)
    }

    private fun row(c: ChatEntity, available: Set<String>, s: AppSettings, now: Long, t: LocalDateTime, zone: ZoneId, n: Int) = ChatRow(
        chat = c,
        available = c.key in available && !c.entryBroken,
        folderColor = s.folder(c.folder)?.color ?: 0,
        birthday = c.birthday.isNotEmpty() && c.birthday == "%02d-%02d".format(t.monthValue, t.dayOfMonth),
        dueToday = c.dueAt > 0 && Instant.ofEpochMilli(c.dueAt).atZone(zone).toLocalDate() == t.toLocalDate(),
        stale = s.staleDays > 0 && now - maxOf(c.lastSeenAt, c.lastRepliedAt) > s.staleDays * DAY,
        candidates = n,
    )

    /** 搜尋名稱、原名、備註、標籤、分組、代號和訊息內容，全形半形都通。 */
    fun matches(c: ChatEntity, foldedQuery: String): Boolean =
        listOf(c.shownName, c.displayName, c.note, c.tags, c.folder, c.codeName, c.slug, c.phone, c.lastPreview.orEmpty())
            .any { foldedQuery in MessageFilter.fold(it) }

    private fun visible(r: ChatRow, s: AppSettings, f: Filter, t: LocalDateTime): Boolean {
        val c = r.chat
        if (f == Filter.Archived) return c.archived
        if (c.archived) return false
        return when (f) {
            Filter.Waiting -> c.status == Status.REPLY || c.status == Status.DOCS || c.unread > 0
            Filter.Lost -> !r.available
            Filter.Stale -> r.stale
            Filter.Today -> r.dueToday || r.birthday
            is Filter.Folder -> c.folder == f.name
            else -> {
                if (c.urgent) return true
                if (s.focusFolder.isNotEmpty()) return c.folder == s.focusFolder
                val solo = s.folders.filter { it.soloInside && it.hasWindow && inWindow(it, t) }
                if (solo.isNotEmpty()) return solo.any { it.name == c.folder }
                val rule = s.folder(c.folder) ?: return true
                !(rule.hideOutside && !inWindow(rule, t))
            }
        }
    }

    private fun sort(rows: List<ChatRow>, s: AppSettings, t: LocalDateTime): List<ChatRow> {
        val recent = if (s.recentThree) rows.sortedByDescending { it.chat.sortTime }.take(3).map { it.chat.key }.toSet() else emptySet()
        fun rank(r: ChatRow): Int = when {
            r.chat.urgent -> 0
            r.birthday -> 1
            r.chat.pinned -> 2
            s.folder(r.chat.folder)?.let { it.topInside && inWindow(it, t) } == true -> 3
            r.chat.key in recent -> 4
            else -> 5
        }
        val inner: Comparator<ChatRow> = when (s.sort) {
            Sort.NAME -> compareBy { MessageFilter.fold(it.chat.shownName) }
            Sort.DUE -> compareBy<ChatRow> { if (it.chat.dueAt > 0) it.chat.dueAt else Long.MAX_VALUE }.thenByDescending { it.chat.sortTime }
            Sort.CUSTOM -> compareBy<ChatRow> { it.chat.sortOrder }.thenByDescending { it.chat.sortTime }
            else -> compareByDescending { it.chat.sortTime }
        }
        return rows.sortedWith(compareBy<ChatRow> { rank(it) }.then(inner))
    }

    fun inWindow(r: FolderRule, t: LocalDateTime): Boolean {
        val minute = t.hour * 60 + t.minute
        // 跨午夜的時段，凌晨那一段算前一天的班
        val day = if (r.start > r.end && r.end >= 0 && minute < r.end) t.minusDays(1) else t
        return (r.days == 0 || r.days and (1 shl (day.dayOfWeek.value - 1)) != 0) && inRange(r.start, r.end, minute)
    }

    /** 專注模式或「時段內只看這一組」時，其他聊天室不出聲。 */
    fun muted(c: ChatEntity, s: AppSettings, t: LocalDateTime): Boolean {
        if (s.focusFolder.isNotEmpty()) return c.folder != s.focusFolder
        val solo = s.folders.filter { it.soloInside && it.hasWindow && inWindow(it, t) }
        return solo.isNotEmpty() && solo.none { it.name == c.folder }
    }

    /** 支援跨午夜，例如 22:00 到 07:00。 */
    fun inRange(start: Int, end: Int, minute: Int): Boolean = when {
        start < 0 || end < 0 || start == end -> true
        start < end -> minute in start until end
        else -> minute >= start || minute < end
    }

    /** 到期後要收起或刪除的聊天室。 */
    data class Housekeeping(val archive: List<String>, val delete: List<String>)

    fun housekeeping(chats: List<ChatEntity>, s: AppSettings, now: Long): Housekeeping {
        val archive = mutableListOf<String>(); val delete = mutableListOf<String>()
        for (c in chats) {
            val idle = now - c.lastSeenAt
            val rule = s.folder(c.folder); val end = rule?.endDate ?: 0
            when {
                c.expire == Expire.DELETE && now > (if (c.dueAt > 0) c.dueAt else c.lastSeenAt) + DAY -> delete += c.key
                rule?.dropNextDay == true && !c.pinned && now > maxOf(c.dueAt, c.lastSeenAt) + DAY -> delete += c.key
                s.deleteDays > 0 && !c.pinned && idle > s.deleteDays * DAY -> delete += c.key
                c.archived -> Unit
                c.expire == Expire.ARCHIVE && c.dueAt > 0 && now > c.dueAt + DAY -> archive += c.key
                end > 0 && now > end + DAY -> archive += c.key
                s.autoArchiveDays > 0 && !c.pinned && idle > s.autoArchiveDays * DAY -> archive += c.key
            }
        }
        return Housekeeping(archive, delete)
    }

    const val DAY = 86_400_000L
}
