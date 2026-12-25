package com.kamaje122.kamaline.core

import com.kamaje122.kamaline.data.AppSettings
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.data.ChatOrganizer
import com.kamaje122.kamaline.data.ChatRow
import com.kamaje122.kamaline.data.Status

/** 每天（或每週一）早上的整理。純函式，方便測試。 */
object Digest {
    data class Report(val title: String, val body: String, val filter: String)

    fun build(rows: List<ChatRow>, since: Long, name: (ChatEntity) -> String): Report? {
        val list = rows.filter { !it.chat.archived }
        val important = list.filter { it.chat.pinned || it.chat.folder.isNotEmpty() || it.chat.dueAt > 0 }
        val lost = important.filter { !it.available }
        val night = list.filter { it.chat.unread > 0 && it.chat.lastSeenAt >= since }
        val wait = list.filter { it.chat.status == Status.REPLY || it.chat.status == Status.DOCS }
        val today = list.filter { it.dueToday }
        val birthday = list.filter { it.birthday }
        fun line(head: String, l: List<ChatRow>) = if (l.isEmpty()) null else
            "$head ${l.size} 位：" + l.take(6).joinToString("、") { name(it.chat) } + if (l.size > 6) "…" else ""
        val lines = listOfNotNull(
            line("🎂 今天生日", birthday), line("📅 今天的預約", today), line("🌙 昨晚到現在的新訊息", night),
            line("📝 等你回覆或補件", wait), line("🔴 要等對方傳訊息才能開", lost),
        )
        if (lines.isEmpty()) return null
        val filter = when { today.isNotEmpty() || birthday.isNotEmpty() -> "today"; night.isNotEmpty() || wait.isNotEmpty() -> "waiting"; else -> "lost" }
        return Report("KamaLine 今日整理", lines.joinToString("\n"), filter)
    }

    fun rows(chats: List<ChatEntity>, available: Set<String>, s: AppSettings) =
        ChatOrganizer.arrange(chats, available, s.copy(focusFolder = "", folders = s.folders.map { it.copy(hideOutside = false, soloInside = false) }))
}
