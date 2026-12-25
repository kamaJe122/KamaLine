package com.kamaje122.kamaline.core

import android.net.Uri
import com.kamaje122.kamaline.data.Alert
import com.kamaje122.kamaline.data.AppSettings
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.data.FolderRule
import com.kamaje122.kamaline.ui.common.qrBitmap
import com.kamaje122.kamaline.update.UpdateManager
import com.kamaje122.kamaline.util.KeyUtil
import com.kamaje122.kamaline.util.LinkBuilder
import com.kamaje122.kamaline.util.LinkFormats
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class CoreTest {
    private val now = LocalDateTime.of(2025, 9, 6, 23, 55)

    @Test fun `範本帶入`() {
        assertEquals("23:55 回報", Templates.fill("{時間} 回報", "", now)); assertEquals("約 00:05 到", Templates.fill("約 {+10分} 到", "", now))
        assertEquals("王先生您好 9/6 星期六", Templates.fill("{稱呼}您好 {日期} {星期}", "王先生", now))
        assertEquals(listOf("時間", "地點"), Templates.blanks("[時間] 在 [地點] 集合").map { it.label })
        assertEquals("今天可出 30 箱", Templates.fill("今天可出 [箱數:30] 箱", "", now)); assertEquals("今天可出 12 箱", Templates.fill("今天可出 [箱數:30] 箱", "", now, mapOf("箱數" to "12")))
        assertEquals(listOf("平安", "中秋快樂"), Templates.forMonth(listOf("平安", "1月：新年快樂", "9月:中秋快樂"), 9))
        assertEquals(listOf("1月號已出刊"), Templates.forMonth(listOf("1月號已出刊"), 5))
    }

    @Test fun `找空檔會避開行程`() {
        val from = LocalDateTime.of(2025, 9, 6, 8, 0)
        val busy = listOf(FreeSlots.Busy(from.withHour(9), from.withHour(12)))
        val s = FreeSlots.find(busy, from, days = 1)
        assertEquals(listOf(12, 15), s.map { it.hour }); assertTrue("9/6（六）12:00" in FreeSlots.text(s))
        assertTrue(FreeSlots.find(listOf(FreeSlots.Busy(from, from.plusDays(9))), from).isEmpty())
    }

    @Test fun `怪網址不會閃退`() {
        for (u in listOf("kamaline:open?c=a9993e3647", "kamaline://open", "kamaline://open?c=../../x", "https://a/?c=a9993e3647", "kamaline://open?c=%", "kamaline://open?c=" + "a".repeat(99)))
            assertNull(u, LinkBuilder.parse(Uri.parse(u)))
        assertNull(LinkBuilder.parse(null))
        val t = LinkBuilder.parse(Uri.parse(LinkBuilder.replyLink("brand-a", "訂單 1&2=3")))!!
        assertEquals("brand-a", t.code); assertTrue(t.reply); assertEquals("訂單 1&2=3", t.text)
        assertTrue(LinkBuilder.webLink("a9993e3647").endsWith("/KamaLine/#c=a9993e3647"))
    }

    @Test fun `複製成表格`() {
        val c = ChatEntity("a9993e3647", "x", "SHORTCUT_ID", "A|B[1]<b>", null, false, null, 1, note = "=SUM(1)\n第二行")
        val f: (ChatEntity) -> String = { it.shownName }
        assertEquals(3, LinkFormats.text(LinkFormats.Kind.TABLE, listOf(c), f).lines().size)
        assertEquals("[💬 A|B［1］<b>](${LinkBuilder.webLink(c.key)})", LinkFormats.text(LinkFormats.Kind.NOTION, listOf(c), f))
        val tsv = LinkFormats.text(LinkFormats.Kind.SHEET, listOf(c), f).lines(); assertEquals(2, tsv.size); assertEquals("'=SUM(1) 第二行", tsv[1].split('\t')[3])
        assertTrue("&lt;b&gt;" in LinkFormats.html(LinkFormats.Kind.TABLE, listOf(c), f)!!)
    }

    @Test fun `提醒等級`() {
        val c = ChatEntity("k", "k", "SHORTCUT_ID", "k", null, false, null, 1, folder = "勤務")
        val s = AppSettings(folders = listOf(FolderRule("勤務", alert = Alert.VIBRATE)), urgentAlert = Alert.INSIST)
        assertEquals(Alert.VIBRATE, Notifier.levelFor(c, false, s)); assertEquals(Alert.INSIST, Notifier.levelFor(c, true, s))
        assertEquals(Alert.SPECIAL, Notifier.levelFor(c.copy(alert = Alert.SPECIAL), false, s)); assertEquals(Alert.NONE, Notifier.levelFor(c.copy(folder = ""), false, s))
        val morning = AppSettings(folders = listOf(FolderRule("勤務", start = 240, end = 480, alert = Alert.NORMAL)))
        assertEquals("清晨出聲", Alert.NORMAL, Notifier.levelFor(c, false, morning, now.withHour(5))); assertEquals("其他時間不出聲", Alert.NONE, Notifier.levelFor(c, false, morning, now.withHour(14)))
    }

    @Test fun `晨報時間`() {
        assertEquals(LocalDateTime.of(2025, 9, 7, 8, 0), Scheduler.nextDaily(now, 1, 480)); assertEquals(LocalDateTime.of(2025, 9, 8, 8, 0), Scheduler.nextDaily(now, 2, 480))
    }

    @Test fun `密碼只存雜湊`() {
        val h = AppLock.hash("1234"); assertFalse("1234" in h); assertTrue(AppLock.check("1234", h)); assertFalse(AppLock.check("1235", h)); assertFalse(AppLock.check("1234", "壞掉"))
        assertTrue(h != AppLock.hash("1234"))
    }

    @Test fun `22 種職業都能套用且不蓋掉原有內容`() {
        assertEquals(22, JobPacks.all.size); assertEquals(22, JobPacks.all.map { it.name }.toSet().size)
        val mine = AppSettings(templates = listOf("我的範本"), folders = listOf(FolderRule("家人", 7)), urgentWords = listOf("我的字"))
        JobPacks.all.forEach { j ->
            val s = j.apply(mine)
            assertTrue(j.name, "我的範本" in s.templates && "我的字" in s.urgentWords && s.folder("家人")!!.color == 7); assertTrue(j.name, j.templates.isNotEmpty())
            assertEquals("${j.name} 設定存檔再讀回", s, AppSettings.fromJson(JSONObject(s.toJson().toString())))
        }
    }

    @Test fun `更新說明與錯誤訊息`() {
        assertEquals("新增小工具\n修正閃退", UpdateManager.cleanNotes("自動建置：新增小工具\n修正閃退\n\nCo-Authored-By: X <a@b.c>\nClaude-Session: https://claude.ai/code/x\n手機下載下方 APK 安裝；已安裝的話…"))
        assertEquals("目前沒有網路，請連上網路後再試", UpdateManager.networkError(UnknownHostException("api.github.com"))); assertFalse(UpdateManager.networkError(SocketTimeoutException()).any { it in 'a'..'z' })
        fun rel(n: Int, pre: Boolean) = """{"tag_name":"v1.0.$n","prerelease":$pre,"body":"x","html_url":"h","assets":[{"name":"a.apk","browser_download_url":"u$n","size":26000000,"digest":"sha256:${"a".repeat(64)}"}]}"""
        val b = UpdateManager.parseNewest("[${rel(5, false)},${rel(9, true)}]")!!
        assertEquals(9, b.versionCode); assertTrue(b.beta); assertEquals(64, b.sha256.length); assertEquals("24.8 MB", UpdateManager.sizeText(b.size))
    }

    @Test fun `QR 可以產生`() { val b = qrBitmap(LinkBuilder.webLink(KeyUtil.randomCode()), 200); assertEquals(200, b.width) }
}
