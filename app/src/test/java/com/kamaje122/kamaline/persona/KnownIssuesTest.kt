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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Ignore
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** 快速回覆測試，以及職業測試找到的已知問題。標了 @Ignore 的目前會失敗，修好後把 @Ignore 拿掉。 */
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
    @After fun close() { app.database.close() }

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
            compose.onNodeWithText("沒有快速回覆入口", substring = true).assertIsDisplayed()
        }
    }

    @Ignore("已知問題：訊息寫入沒有排隊，較舊的訊息可能蓋掉最新的")
    @Test fun 大量訊息時保留最新一則() {
        repeat(20) { r ->
            repeat(200) { post(Msg("急診群", "msg$it", "b$r"), it.toLong()) }
            Thread.sleep(1200); assertEquals("msg199", chat("b$r").lastPreview)
        }
    }

    @Ignore("已知問題：重新命名的同時收到訊息，自訂名稱會消失")
    @Test fun 訊息湧入時重新命名不會遺失() {
        repeat(20) { r ->
            post(Msg("群", "0", "r$r"), 0); Thread.sleep(60)
            repeat(30) { post(Msg("群", "$it", "r$r"), it.toLong()); if (it == 10) runBlocking { app.repository.rename(KeyUtil.keyOf("r$r"), "自訂") } }
            Thread.sleep(250); assertEquals("自訂", chat("r$r").customName)
        }
    }

    @Ignore("已知問題：沒帶入口的通知會蓋掉原本可用的入口")
    @Test fun 沒帶入口的通知不會蓋掉舊入口() {
        post(Msg("A", "1", "u"), 1); post(Msg("A", "2", "u", hasEntry = false), 2)
        assertTrue(KeyUtil.keyOf("u") in ChatIntentCache.availableKeys.value)
    }

    @Ignore("已知問題：轉螢幕後打到一半的字會消失")
    @Test fun 轉螢幕保留草稿() {
        post(Msg("媽媽", "吃飽沒", "m"), 1); Thread.sleep(300)
        reply("m").use {
            compose.onNode(hasSetTextAction()).performTextInput("等等回家")
            it.recreate(); compose.onNodeWithText("等等回家").assertIsDisplayed()
        }
    }

    @Ignore("已知問題：格式不完整的連結會讓 App 閃退")
    @Test fun 少了斜線的連結不會閃退() {
        Robolectric.buildActivity(
            OpenChatActivity::class.java, Intent(Intent.ACTION_VIEW, Uri.parse("kamaline:open?c=a9993e3647")),
        ).create()
    }
}
