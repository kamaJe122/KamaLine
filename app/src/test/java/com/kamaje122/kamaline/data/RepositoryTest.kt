package com.kamaje122.kamaline.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.kamaje122.kamaline.parser.KeySource
import com.kamaje122.kamaline.parser.ParsedChat
import com.kamaje122.kamaline.util.KeyUtil
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class RepositoryTest {
    private val ctx: Context = ApplicationProvider.getApplicationContext()
    private val db = Room.inMemoryDatabaseBuilder(ctx, AppDatabase::class.java).build()
    private val repo = ChatRepository(db.chatDao())
    @After fun close() = db.close()

    private fun p(raw: String, text: String = "嗨", src: KeySource = KeySource.SHORTCUT_ID, name: String = raw) =
        ParsedChat(KeyUtil.keyOf(raw), raw, src, name, text, false)

    @Test fun `用名字識別的聊天室連結代號不能反推`() = runBlocking {
        val c = repo.recordNotification(p("王小美", src = KeySource.TITLE), 1).chat
        assertTrue(c.linkId.startsWith("r")); assertNotEquals(KeyUtil.keyOf("王小美"), c.linkId)
        assertEquals("新連結", c.key, repo.resolve(c.linkId)); assertEquals("舊連結仍可用", c.key, repo.resolve(KeyUtil.keyOf("王小美")))
        // 刪除後再收到訊息，舊連結要恢復
        repo.delete(c.key)
        assertEquals(c.linkId, repo.recordNotification(p("王小美", src = KeySource.TITLE), 2).chat.linkId)
    }

    @Test fun `合併後兩個舊連結都指到同一個`() = runBlocking {
        val a = repo.recordNotification(p("阿明", src = KeySource.TITLE), 1).chat
        val b = repo.recordNotification(p("阿明★", src = KeySource.TITLE), 2).chat
        repo.edit(a.key) { it.copy(note = "買方", tags = "內湖") }
        repo.merge(a.key, b.key)
        assertNull(repo.get(a.key)); assertEquals("買方", repo.get(b.key)!!.note)
        assertEquals(b.key, repo.resolve(a.key)); assertEquals(b.key, repo.resolve(a.linkId))
        // 舊暱稱再傳訊息，也會進到合併後的那一列
        assertEquals(b.key, repo.recordNotification(p("阿明", "又來了", KeySource.TITLE), 3).chat.key)
        assertEquals(1, repo.all().size)
    }

    @Test fun `頭像不同的同名者分成兩列`() = runBlocking {
        val x = p("林同學", src = KeySource.TITLE)
        val a = "a:ff00ff00ff00ff00"; val b = "a:00ff00ff00ff00ff"
        val k1 = repo.locate(x, a); repo.recordNotification(x.copy(key = k1), 1, identity = a)
        val k2 = repo.locate(x, b); repo.recordNotification(x.copy(key = k2), 2, identity = b)
        assertNotEquals(k1, k2); assertEquals(2, repo.all().size)
        assertEquals("同一張頭像略有誤差仍是同一人", k1, repo.locate(x, "a:ff00ff00ff00ff01"))
        // 重新啟動後仍然分得出來
        val again = ChatRepository(db.chatDao()); assertEquals(k1, again.locate(x, a)); assertEquals(k2, again.locate(x, b))
    }

    @Test fun `自訂代號不能重複也不能搶別人的key`() = runBlocking {
        val a = repo.recordNotification(p("a"), 1).chat; val b = repo.recordNotification(p("b"), 1).chat
        assertNull(repo.setSlug(a.key, "Brand-A")); assertEquals(a.key, repo.resolve("brand-a"))
        assertNotNull(repo.setSlug(b.key, "brand-a")); assertNotNull(repo.setSlug(b.key, a.key)); assertNotNull(repo.setSlug(b.key, "中文"))
        assertNull(repo.setSlug(a.key, "brand-a"))
    }

    @Test fun `重複掃到同一則不會多算，洗版不往上跳`() = runBlocking {
        repo.recordNotification(p("g", "公告"), 100)
        repo.recordNotification(p("g", "公告"), 100)
        assertEquals(1, repo.get(KeyUtil.keyOf("g"))!!.unread)
        val c = repo.recordNotification(p("g", "收到"), 200, MessageTraits(lowValue = true)).chat
        assertEquals("收到", c.lastPreview); assertEquals(1, c.unread); assertEquals(100, c.sortTime); assertEquals(2, c.todayCount)
        repeat(5) { repo.recordNotification(p("奶奶", "傳送了圖片"), 10L + it) }
        assertEquals("早安圖洗版只算一則", 1, repo.get(KeyUtil.keyOf("奶奶"))!!.unread)
        val old = repo.recordNotification(p("g", "更早的"), 50).chat
        assertEquals("收到", old.lastPreview)
    }

    @Test fun `備份匯出匯入與密碼`() = runBlocking {
        val c = repo.recordNotification(p("客戶"), 1).chat; repo.setSlug(c.key, "vip-1")
        repo.edit(c.key) { it.copy(note = "=1+1,\"引號\"", folder = "A", birthday = "03-05") }
        val s = AppSettings(templates = listOf("嗨"), pinHash = "secret", folders = listOf(FolderRule("A", 5, 60, 120, topInside = true)))
        val file = Backup.export(repo.all(), repo.allAliases(), s, "pw")
        assertFalse("客戶" in file); assertFalse("secret" in Backup.export(repo.all(), repo.allAliases(), s))
        assertTrue(runCatching { Backup.import(file) }.exceptionOrNull() is Backup.NeedPassword)
        assertTrue(runCatching { Backup.import(file, "x") }.exceptionOrNull() is Backup.BadPassword)
        val back = Backup.import(file, "pw"); repo.deleteAll(); repo.import(back.chats, back.aliases)
        val n = repo.get(repo.resolve("vip-1"))!!
        assertEquals("A", n.folder); assertEquals("03-05", n.birthday); assertNull("訊息內容不匯出", n.lastPreview)
        assertEquals(s.folders, back.settings!!.folders); assertEquals("", back.settings!!.pinHash)
        val csv = Backup.csv(repo.all(), { it.shownName })
        assertTrue(csv.startsWith("\uFEFF")); assertTrue("公式要失效", "\"'=1+1,\"\"引號\"\"\"" in csv)
    }

    /** 從使用者手機上的 v1.0.2 資料庫升級，名稱和資料都要留著。 */
    @Test fun `舊版資料庫升級不會掉資料`() {
        val f = ctx.getDatabasePath("kamaline.db"); f.parentFile!!.mkdirs(); f.delete()
        SQLiteDatabase.openOrCreateDatabase(f, null).use {
            it.execSQL("CREATE TABLE IF NOT EXISTS `chats` (`key` TEXT NOT NULL, `rawKey` TEXT NOT NULL, `keySource` TEXT NOT NULL, `displayName` TEXT NOT NULL, `customName` TEXT, `isGroup` INTEGER NOT NULL, `lastPreview` TEXT, `lastSeenAt` INTEGER NOT NULL, `entryBroken` INTEGER NOT NULL, PRIMARY KEY(`key`))")
            it.execSQL("INSERT INTO chats VALUES('a9993e3647','abc','TITLE','Amy','老客戶',0,'嗨',123,0)")
            it.version = 1
        }
        val real = AppDatabase.create(ctx)
        val c = runBlocking { real.chatDao().get("a9993e3647") }!!
        assertEquals("老客戶", c.shownName); assertEquals("嗨", c.lastPreview); assertEquals("", c.note); assertEquals(123, c.sortTime)
        // 收到新訊息後補上隨機代號，舊連結不變
        val r = ChatRepository(real.chatDao())
        val n = runBlocking { r.recordNotification(ParsedChat("a9993e3647", "abc", KeySource.TITLE, "Amy", "新訊息", false), 200).chat }
        assertEquals("老客戶", n.shownName); assertTrue(n.linkId.startsWith("r")); assertEquals("a9993e3647", r.resolve("a9993e3647"))
        real.close()
    }
}
