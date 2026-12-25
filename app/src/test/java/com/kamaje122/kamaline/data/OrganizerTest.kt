package com.kamaje122.kamaline.data

import com.kamaje122.kamaline.core.Digest
import com.kamaje122.kamaline.parser.MessageFilter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

class OrganizerTest {
    private val zone = ZoneId.of("Asia/Taipei")
    private fun at(s: String) = LocalDateTime.parse(s).atZone(zone).toInstant().toEpochMilli()
    private val now = at("2025-03-05T18:00:00")
    private fun c(k: String, seen: Long = now, f: (ChatEntity) -> ChatEntity = { it }) = f(ChatEntity(k, k, "SHORTCUT_ID", k, null, false, "訊息$k", seen))
    private fun keys(l: List<ChatEntity>, s: AppSettings = AppSettings(), f: Filter = Filter.All, q: String = "", t: Long = now) =
        ChatOrganizer.arrange(l, l.map { it.key }.toSet(), s, f, q, t, zone).map { it.chat.key }

    @Test fun 緊急生日釘選最新依序排() {
        val l = listOf(c("新", now), c("釘", now - 9) { it.copy(pinned = true) }, c("生", now - 8) { it.copy(birthday = "03-05") }, c("急", now - 7) { it.copy(urgent = true) })
        assertEquals(listOf("急", "生", "釘", "新"), keys(l))
    }

    @Test fun 家長群放學後收起但緊急仍出現() {
        val s = AppSettings(folders = listOf(FolderRule("家長群", start = 420, end = 1020, hideOutside = true)))
        val l = listOf(c("一般") { it.copy(folder = "家長群") }, c("受傷") { it.copy(folder = "家長群", urgent = true) }, c("同事"))
        assertEquals(listOf("受傷", "同事"), keys(l, s))
        assertEquals(3, keys(l, s, t = at("2025-03-05T09:00:00")).size)
        assertEquals("點分組仍看得到", 2, keys(l, s, Filter.Folder("家長群")).size)
    }

    @Test fun 交班時段只看交班群() {
        val s = AppSettings(folders = listOf(FolderRule("交班", start = 1050, end = 1110, soloInside = true)))
        val l = listOf(c("交") { it.copy(folder = "交班") }, c("其他"))
        assertEquals(listOf("交"), keys(l, s)); assertEquals(2, keys(l, s, t = at("2025-03-05T12:00:00")).size)
    }

    @Test fun 星期與專注模式() {
        val wed = LocalDateTime.of(2025, 3, 5, 18, 0) // 週三
        val r = FolderRule("班", start = 1320, end = 420, days = 1 shl 2)
        assertTrue("週三晚上", ChatOrganizer.inWindow(r, wed.withHour(23))); assertTrue("週四凌晨算週三的班", ChatOrganizer.inWindow(r, wed.plusDays(1).withHour(3)))
        assertFalse("週四晚上", ChatOrganizer.inWindow(r, wed.plusDays(1).withHour(23)))
        val s = AppSettings(focusFolder = "下一位")
        assertTrue(ChatOrganizer.muted(c("別人"), s, wed)); assertFalse(ChatOrganizer.muted(c("客人") { it.copy(folder = "下一位") }, s, wed)); assertFalse(ChatOrganizer.muted(c("x"), AppSettings(), wed))
    }

    @Test fun 臨時客人分組隔天自動刪除() {
        val s = AppSettings(folders = listOf(FolderRule("臨時客人", dropNextDay = true))); val now = 10 * ChatOrganizer.DAY
        fun g(n: String, seen: Long, pin: Boolean = false, folder: String = "臨時客人", due: Long = 0) = c(n) { it.copy(folder = folder, lastSeenAt = seen, pinned = pin, dueAt = due) }
        val old = now - 2 * ChatOrganizer.DAY
        val h = ChatOrganizer.housekeeping(listOf(g("昨天的", old), g("剛剛的", now - 1000), g("釘選的", old, pin = true), g("別組的", old, folder = "家人"), g("明天才到", old, due = now + 1000)), s, now)
        assertEquals(listOf(c("昨天的").key), h.delete)
    }

    @Test fun 跨午夜時段() {
        assertTrue(ChatOrganizer.inRange(1320, 420, 1400)); assertTrue(ChatOrganizer.inRange(1320, 420, 60)); assertFalse(ChatOrganizer.inRange(1320, 420, 600))
    }

    @Test fun 搜尋備註標籤訊息和全形() {
        val l = listOf(c("A") { it.copy(note = "統編 12345678") }, c("B") { it.copy(tags = "買方,內湖") }, c("C") { it.copy(displayName = "ＡＢＣ公司") })
        assertEquals(listOf("A"), keys(l, q = "１２３４")); assertEquals(listOf("B"), keys(l, q = "內湖")); assertEquals(listOf("C"), keys(l, q = "abc")); assertEquals(listOf("A"), keys(l, q = "訊息a"))
    }

    @Test fun 關掉群組後舊群組一起隱藏() = assertEquals(listOf("人"), keys(listOf(c("人"), c("群") { it.copy(isGroup = true) }), AppSettings(includeGroups = false)))

    @Test fun 排序方式與最近三位() {
        val l = listOf(c("丙", now - 3) { it.copy(dueAt = now + 1, sortOrder = 2) }, c("甲", now - 2) { it.copy(sortOrder = 1) }, c("乙", now - 1) { it.copy(dueAt = now + 9, sortOrder = 3) })
        assertEquals(listOf("丙", "乙", "甲"), keys(l, AppSettings(sort = Sort.DUE))); assertEquals(listOf("甲", "丙", "乙"), keys(l, AppSettings(sort = Sort.CUSTOM)))
        val five = (1..5).map { c("$it", now - it) }
        assertEquals(listOf("1", "2", "3", "4", "5"), keys(five.shuffled(), AppSettings(sort = Sort.NAME, recentThree = true)))
    }

    @Test fun 過期整理() {
        val d = ChatOrganizer.DAY
        val l = listOf(
            c("臨時", now - 2 * d) { it.copy(expire = Expire.DELETE) }, c("剛來", now) { it.copy(expire = Expire.DELETE) },
            c("預約過", now) { it.copy(expire = Expire.ARCHIVE, dueAt = now - 2 * d) }, c("團", now) { it.copy(folder = "東京團") }, c("舊客", now - 400 * d), c("釘", now - 400 * d) { it.copy(pinned = true) },
        )
        val h = ChatOrganizer.housekeeping(l, AppSettings(autoArchiveDays = 365, folders = listOf(FolderRule("東京團", endDate = now - 2 * d))), now)
        assertEquals(listOf("臨時"), h.delete); assertEquals(listOf("預約過", "團", "舊客"), h.archive)
    }

    @Test fun 訊息分辨() {
        val low = AppSettings.DEFAULT_LOW
        for (t in listOf("收到", "收到！", "👍👍", "早安", "ＯＫ", "謝謝老師🙏")) assertTrue(t, MessageFilter.isLowValue(t, low))
        for (t in listOf("收到貨了嗎", "早安，孩子今天發燒", "3")) assertFalse(t, MessageFilter.isLowValue(t, low))
        assertTrue(MessageFilter.hasUrgent("我們ＰＯ掛了", listOf("po"))); assertFalse(MessageFilter.hasUrgent(null, listOf("急")))
        assertTrue(MessageFilter.isNonChat("小明", "未接來電", null, 0)); assertFalse(MessageFilter.isNonChat("LINE Pay 討論群", "晚上吃什麼", null, 0))
        assertTrue(MessageFilter.isNonChat("小明", "嗨", "call", 0))
    }

    @Test fun 晨報內容() {
        val l = listOf(c("客戶") { it.copy(pinned = true, unread = 2) }, c("約") { it.copy(dueAt = now + 1000) }, c("路人"))
        val rows = ChatOrganizer.arrange(l, setOf("路人"), AppSettings(), now = now, zone = zone)
        val r = Digest.build(rows, now - 1000) { it.shownName }
        assertNotNull(r); assertTrue("今天的預約 1 位：約" in r!!.body); assertTrue("要等對方傳訊息才能開 2 位" in r.body); assertEquals("today", r.filter)
        assertNull(Digest.build(rows.filter { it.chat.key == "路人" }, now + 1) { it.shownName })
    }
}
