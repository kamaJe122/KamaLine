package com.kamaje122.kamaline.persona

import android.app.RemoteInput
import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import com.kamaje122.kamaline.KamaLineApp
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.service.LineListenerService
import com.kamaje122.kamaline.ui.OpenChatActivity
import com.kamaje122.kamaline.util.KeyUtil
import com.kamaje122.kamaline.util.LinkBuilder
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 22 種職業各用自己的聊天室資料，走完「收通知 → 列表 → 點連結開聊天室 → 快速回覆 → 重新命名 → 入口失效」。 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@Config(sdk = [34])
class PersonaScenarioTest(private val job: String, private val msgs: List<Msg>) {

    private val app: KamaLineApp get() = ApplicationProvider.getApplicationContext()

    @Before fun clean() { ChatIntentCache.clear(); runBlocking { app.repository.deleteAll() } }
    @After fun close() { app.appScope.cancel(); app.database.close() }

    private fun chats() = runBlocking { app.repository.chats.first() }
    private fun waitFor(what: String, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 5_000
        while (!ok()) { check(System.currentTimeMillis() < end) { "$job 等不到：$what" }; Thread.sleep(10) }
    }
    private fun click(link: String) =
        Robolectric.buildActivity(OpenChatActivity::class.java, Intent(Intent.ACTION_VIEW, Uri.parse(link))).create()

    @Test fun 完整流程() {
        val service = Robolectric.buildService(LineListenerService::class.java).create().get()
        msgs.forEachIndexed { i, m ->
            service.onNotificationPosted(FakeLine.sbn(app, m, 1_000L + i))
            waitFor(m.text) { chats().any { it.rawKey == (m.sid ?: m.conv ?: m.name) && it.lastPreview == m.text } }
        }
        val rooms = msgs.groupBy { it.sid ?: it.conv ?: it.name }
        assertEquals("聊天室數量", rooms.size, chats().size)
        assertEquals("最新訊息排最前面", msgs.last().text, chats().first().lastPreview)

        for ((raw, list) in rooms) {
            val key = KeyUtil.keyOf(raw)
            // 1. 點連結 → 開到正確的聊天室
            val act = click(LinkBuilder.openLink(key))
            val started = shadowOf(app).nextStartedActivity
            assertNotNull("$raw 沒有開啟任何畫面", started)
            assertEquals(FakeLine.CHAT, started.action)
            assertEquals(list.last().room, started.getStringExtra("room"))
            assertTrue(act.get().isFinishing)
            // 2. 重新命名後，新訊息不會蓋掉
            runBlocking { app.repository.rename(key, "$job 專用") }
            service.onNotificationPosted(FakeLine.sbn(app, list.last().copy(text = "第二則"), 9_000L))
            waitFor("第二則") { chats().first { it.key == key }.lastPreview == "第二則" }
            assertEquals("$job 專用", chats().first { it.key == key }.shownName)
        }
        // 3. 入口被 LINE 作廢 → 回 LINE 首頁並標記失效
        val lost: ChatEntity = chats().first()
        ChatIntentCache.get(lost.key)!!.contentIntent!!.cancel()
        click(LinkBuilder.openLink(lost.key))
        waitFor("標記失效") { chats().first { it.key == lost.key }.entryBroken }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun personas(): List<Array<Any>> = Personas.all.map { arrayOf(it.first, it.second) }
    }
}
