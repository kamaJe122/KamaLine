package com.kamaje122.kamaline.persona

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.kamaje122.kamaline.KamaLineApp
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.service.LineListenerService
import com.kamaje122.kamaline.ui.OpenChatActivity
import com.kamaje122.kamaline.ui.QuickReplyActivity
import com.kamaje122.kamaline.util.KeyUtil
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 快速回覆測試，以及 22 種職業試用時找到的問題；這些都修好了，留著防止再發生。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class KnownIssuesTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app: KamaLineApp get() = ApplicationProvider.getApplicationContext()
    private val service by lazy { Robolectric.buildService(LineListenerService::class.java).create().get() }
    private fun chat(raw: String) = runBlocking { app.repository.chats.first().first { it.rawKey == raw } }
    private fun post(m: Msg, time: Long) = service.onNotificationPosted(FakeLine.sbn(app, m, time))
    private fun reply(raw: String) =
        ActivityScenario.launch<QuickReplyActivity>(QuickReplyActivity.intent(app, KeyUtil.keyOf(raw)))

    @Before fun clean() { ChatIntentCache.clear(); runBlocking { app.repository.deleteAll() } }
    @After fun close() { app.appScope.cancel(); app.database.close() }

    /** 等到條件成立，再多等一下確認沒有被後來的寫入蓋掉。 */
    private fun settle(ok: () -> Boolean) { val end = System.currentTimeMillis() + 3_000; while (!ok() && System.currentTimeMillis() < end) Thread.sleep(10); Thread.sleep(60) }

    @Test fun 快速回覆會送到LINE() {
        post(Msg("媽媽", "吃飽沒", "m"), 1); Thread.sleep(300)
        reply("m").use {
            compose.onNodeWithText("送出").assertIsNotEnabled()
            compose.onNode(hasSetTextAction()).performTextInput("吃飽了")
            compose.onNodeWithText("送出").performClick(); compose.waitForIdle()
            val sent = shadowOf(app).broadcastIntents.last { it.action == FakeLine.REPLY }
            assertEquals("吃飽了", android.app.RemoteInput.getResultsFromIntent(sent).getCharSequence("k").toString())
        }
    }

    @Test fun 沒有入口時快速回覆顯示錯誤() {
        reply("nobody").use {
            compose.onNode(hasSetTextAction()).performTextInput("在嗎")
            compose.onNodeWithText("送出").performClick()
            compose.onNodeWithText("現在不能快速回覆", substring = true).assertIsDisplayed()
        }
    }

    @Test fun 大量訊息時保留最新一則() {
        repeat(20) { r ->
            repeat(200) { post(Msg("急診群", "msg$it", "b$r"), it.toLong()) }
            settle { chat("b$r").lastPreview == "msg199" }; assertEquals("msg199", chat("b$r").lastPreview)
        }
    }

    @Test fun 訊息湧入時重新命名不會遺失() {
        repeat(20) { r ->
            post(Msg("群", "0", "r$r"), 0); Thread.sleep(60)
            repeat(30) { post(Msg("群", "$it", "r$r"), it.toLong()); if (it == 10) runBlocking { app.repository.rename(KeyUtil.keyOf("r$r"), "自訂") } }
            settle { chat("r$r").lastPreview == "29" }; assertEquals("自訂", chat("r$r").customName)
        }
    }

    @Test fun 沒帶入口的通知不會蓋掉舊入口() {
        post(Msg("A", "1", "u"), 1); post(Msg("A", "2", "u", hasEntry = false), 2)
        assertTrue(KeyUtil.keyOf("u") in ChatIntentCache.availableKeys.value)
    }

    @Test fun 轉螢幕保留草稿() {
        post(Msg("媽媽", "吃飽沒", "m"), 1); Thread.sleep(300)
        reply("m").use {
            compose.onNode(hasSetTextAction()).performTextInput("等等回家")
            it.recreate(); compose.onNodeWithText("等等回家").assertIsDisplayed()
        }
    }

    @Test fun 少了斜線的連結不會閃退() {
        Robolectric.buildActivity(
            OpenChatActivity::class.java, Intent(Intent.ACTION_VIEW, Uri.parse("kamaline:open?c=a9993e3647")),
        ).create()
    }

    private fun open(link: String) = Robolectric.buildActivity(OpenChatActivity::class.java, Intent(Intent.ACTION_VIEW, Uri.parse(link))).create()
    private fun started() = shadowOf(app).nextStartedActivity

    @Test fun 入口失效時不會打開LINE() {
        post(Msg("Amy", "嗨", "amy"), 1); Thread.sleep(200)
        ChatIntentCache.get(KeyUtil.keyOf("amy"))!!.contentIntent!!.cancel()
        val act = open("kamaline://open?c=${KeyUtil.keyOf("amy")}")
        assertEquals("不可以自己跳到別的畫面", null, started())
        assertTrue("要留在 KamaLine 詢問", !act.get().isFinishing)
    }

    @Test fun 被系統關掉再恢復後同名仍要先選() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        post(Msg("外送客人", "我在樓下", room = "a"), 1); post(Msg("外送客人", "多久會到", room = "b"), 2); post(Msg("媽媽", "吃飽沒", "m"), 3); Thread.sleep(200)
        val keeper = com.kamaje122.kamaline.core.EntryKeeper
        keeper.save(app); ChatIntentCache.clear(); assertEquals(3, keeper.restore(app))
        assertEquals(listOf("多久會到", "我在樓下"), ChatIntentCache.candidates(chat("外送客人").key).map { it.preview })
        assertEquals("只有同名的才需要留訊息", null, ChatIntentCache.get(KeyUtil.keyOf("m"))!!.preview)
        open("kamaline://open?c=${chat("外送客人").key}"); assertEquals(null, started())
        open("kamaline://open?c=${KeyUtil.keyOf("m")}"); assertEquals("m", started().getStringExtra("room"))
    }

    @Test fun 剛開機等入口時同名也要先選() {
        android.provider.Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", com.kamaje122.kamaline.util.PermissionUtil.listenerComponent(app).flattenToString())
        post(Msg("外送客人", "我在樓下", room = "a"), 1); post(Msg("外送客人", "多久會到", room = "b"), 2); Thread.sleep(200)
        val key = chat("外送客人").key; ChatIntentCache.clear(); compose.mainClock.autoAdvance = false // 等待的轉圈動畫不會停，改成手動往前
        val act = open("kamaline://open?c=$key").start().resume().visible(); val main = shadowOf(android.os.Looper.getMainLooper())
        post(Msg("外送客人", "我在樓下", room = "a"), 3); post(Msg("外送客人", "多久會到", room = "b"), 4)
        repeat(10) { main.idleFor(java.time.Duration.ofMillis(100)); compose.mainClock.advanceTimeByFrame(); Thread.sleep(20) }
        assertEquals("不能直接打開", null, started()); assertTrue(!act.get().isFinishing)
        compose.onNodeWithText("個人都叫「外送客人」", substring = true).assertIsDisplayed()
    }

    @Test fun 上鎖時點連結不會露出名字() {
        post(Msg("當事人甲", "開庭改期", "x"), 1); Thread.sleep(200); ChatIntentCache.clear()
        com.kamaje122.kamaline.core.AppLock.unlocked.value = false
        app.settings.update { it.copy(pinHash = com.kamaje122.kamaline.core.AppLock.hash("2580")) }
        try {
            open("kamaline://open?c=${KeyUtil.keyOf("x")}").start().resume().visible(); compose.waitForIdle()
            compose.onNodeWithText("已上鎖", substring = true).assertIsDisplayed()
            compose.onNodeWithText("當事人甲", substring = true).assertDoesNotExist()
        } finally { app.settings.update { it.copy(pinHash = "") } }
    }

    @Test fun 同名的兩個人不會直接打開() {
        post(Msg("外送客人", "我在樓下", room = "a"), 1); post(Msg("外送客人", "多久會到", room = "b"), 2); Thread.sleep(200)
        val c = chat("外送客人")
        assertTrue(c.needsChoice)
        assertEquals(2, ChatIntentCache.candidates(c.key).size)
        val act = open("kamaline://open?c=${c.key}")
        assertEquals(null, started()); assertTrue(!act.get().isFinishing)
        // 快速回覆也要先選人
        assertTrue(com.kamaje122.kamaline.core.Replier.send(app, c, c.key, "好").orEmpty().contains("同名"))
        // 確認是同一個人之後就直接開
        runBlocking { app.repository.edit(c.key) { it.copy(samePerson = true) } }; ChatIntentCache.collapse(c.key)
        open("kamaline://open?c=${c.key}")
        assertEquals("b", started().getStringExtra("room"))
    }

    @Test fun 來電和LINEPay不會變成聊天室() {
        post(Msg("LINE", "LINE通話來電…", reply = false), 1); post(Msg("LINE Pay", "付款完成", reply = false), 2)
        post(Msg("媽媽", "語音通話來電中", "m"), 3); post(Msg("媽媽", "剛剛沒接到你的來電，不好意思", "m"), 4); Thread.sleep(200)
        val all = runBlocking { app.repository.chats.first() }
        assertEquals(listOf("媽媽"), all.map { it.displayName }); assertEquals("剛剛沒接到你的來電，不好意思", all[0].lastPreview)
    }

    @Test fun 在LINE讀過後紅點消失但入口還在() {
        post(Msg("媽媽", "吃飽沒", "m"), 1); post(Msg("媽媽", "人呢", "m"), 2); Thread.sleep(200)
        assertEquals(2, chat("m").unread)
        service.onNotificationRemoved(FakeLine.sbn(app, Msg("媽媽", "人呢", "m"), 2), null, 8); Thread.sleep(200)
        assertEquals(0, chat("m").unread); assertTrue(KeyUtil.keyOf("m") in ChatIntentCache.availableKeys.value)
    }

    @Test fun 開啟前確認時先停下來() {
        post(Msg("屋主王", "嗨", "w"), 1); Thread.sleep(200)
        runBlocking { app.repository.edit(KeyUtil.keyOf("w")) { it.copy(confirmOpen = true) } }
        val act = open("kamaline://open?c=${KeyUtil.keyOf("w")}")
        assertEquals(null, started()); assertTrue(!act.get().isFinishing)
    }

    @Test fun 外部連結只能預填不能送出() {
        post(Msg("客服", "在嗎", "s"), 1); Thread.sleep(200)
        val before = shadowOf(app).broadcastIntents.count { it.action == FakeLine.REPLY }
        ActivityScenario.launch<QuickReplyActivity>(QuickReplyActivity.intent(app, KeyUtil.keyOf("s"), "訂單 123")).use {
            compose.onNodeWithText("訂單 123").assertIsDisplayed()
            assertEquals(before, shadowOf(app).broadcastIntents.count { it.action == FakeLine.REPLY })
        }
    }

    @Test fun 自動化要開啟且密語正確() {
        post(Msg("家", "嗨", "h"), 1); Thread.sleep(200)
        fun sent() = shadowOf(app).broadcastIntents.count { it.action == FakeLine.REPLY }
        fun call(token: String) {
            com.kamaje122.kamaline.core.AutomationReceiver().onReceive(app, Intent().putExtra("token", token).putExtra("c", KeyUtil.keyOf("h")).putExtra("text", "到家了"))
            Thread.sleep(300)
        }
        val n = sent()
        call("abcdefghijk"); assertEquals("預設關閉", n, sent())
        app.settings.update { it.copy(automation = true, automationToken = "abcdefghijk") }
        call("wrong-token"); assertEquals("密語不對", n, sent())
    }
}
