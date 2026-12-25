package com.kamaje122.kamaline.ui

import android.graphics.Bitmap
import android.view.View
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.kamaje122.kamaline.KamaLineApp
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.core.JobPacks
import com.kamaje122.kamaline.data.AppSettings
import com.kamaje122.kamaline.data.Status
import com.kamaje122.kamaline.data.Theme
import com.kamaje122.kamaline.persona.FakeLine
import com.kamaje122.kamaline.persona.Msg
import com.kamaje122.kamaline.service.LineListenerService
import com.kamaje122.kamaline.util.KeyUtil
import kotlinx.coroutines.cancel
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
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 每個畫面都實際打開一次，並操作主要功能。設定環境變數 KM_SHOTS 時會另存截圖。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rTW-w400dp-h1500dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ScreensTest {
    private val app: KamaLineApp get() = ApplicationProvider.getApplicationContext()

    @get:Rule(order = 0) val seed = object : org.junit.rules.ExternalResource() {
        override fun before() {
            ChatIntentCache.clear()
            app.settings.update { AppSettings(setupDone = true, autoCheckUpdate = false) }
            runBlocking { app.repository.deleteAll() }
            val svc = Robolectric.buildService(LineListenerService::class.java).create().get()
            val now = System.currentTimeMillis()
            listOf(
                Msg("媽媽", "晚上回來吃飯嗎？", "mom"), Msg("老闆", "EP12 明天要改片頭，急", "boss"), Msg("阿哲", "倉庫已出貨", "wh", "倉庫出貨群", true),
                Msg("王先生", "這週六可以看屋嗎？", "wang"), Msg("外送客人", "我在樓下", room = "a"), Msg("外送客人", "多久會到？", room = "b"),
            ).forEachIndexed { i, m -> svc.onNotificationPosted(FakeLine.sbn(app, m, now - 600_000 + i)) }
            val end = now + 5000
            while (runBlocking { app.repository.all() }.size < 5 && System.currentTimeMillis() < end) Thread.sleep(10)
        }
    }
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Before fun ready() { until { compose.onAllNodesWithText("媽媽", substring = true).fetchSemanticsNodes().isNotEmpty() } }
    @After fun close() { app.appScope.cancel(); app.database.close() }

    private fun shot(name: String) {
        val dir = System.getenv("KM_SHOTS") ?: return
        compose.waitForIdle()
        val v: View = compose.activity.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { v.draw(android.graphics.Canvas(b)) }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun wait(text: String) = until { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    /** 資料庫在背景執行緒，要一邊讓主執行緒處理事件一邊等。 */
    private fun until(ok: () -> Boolean) {
        val end = System.currentTimeMillis() + 6_000
        while (true) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); compose.mainClock.advanceTimeByFrame(); compose.waitForIdle()
            if (ok()) return
            if (System.currentTimeMillis() > end) { shot("timeout"); throw AssertionError("等太久") }
            Thread.sleep(10)
        }
    }
    private fun set(change: (AppSettings) -> AppSettings) { app.settings.update(change); compose.waitForIdle() }
    private fun edit(raw: String, change: (com.kamaje122.kamaline.data.ChatEntity) -> com.kamaje122.kamaline.data.ChatEntity) = runBlocking { app.repository.edit(KeyUtil.keyOf(raw), change) }
    private fun back() { compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }; compose.waitForIdle() }

    @Test fun 主畫面與搜尋() {
        edit("mom") { it.copy(pinned = true, birthday = "%02d-%02d".format(java.time.LocalDate.now().monthValue, java.time.LocalDate.now().dayOfMonth)) }
        edit("wang") { it.copy(folder = "買方", note = "三房，預算 1800 萬", tags = "內湖,急件", status = Status.REPLY, dueAt = System.currentTimeMillis() + 60_000) }
        wait("三房"); shot("home")
        compose.onNodeWithText("📁 買方 1").performClick(); wait("王先生")
        until { compose.onAllNodesWithText("倉庫出貨群").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("全部").performClick()
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("１８００"); until { compose.onAllNodesWithText("📌 媽媽").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithText("王先生").assertIsDisplayed()
    }

    @Test fun 設定每一頁都打得開() {
        compose.onNodeWithContentDescription("設定").performClick(); compose.waitForIdle(); shot("settings")
        for ((title, inside) in listOf(
            "紀錄與過濾" to "記住最後一則訊息", "防止傳錯人" to "同名時先問我", "分組與排序" to "排列方式", "快速回覆" to "常用回覆", "提醒與鈴聲" to "看到這些字就標紅、排第一",
            "隱私與上鎖" to "匿名模式", "外觀與操作" to "主題", "桌面與大按鈕" to "加入小工具", "職業設定" to "選一種，一次放好", "更新" to "也接收測試版", "備份與換手機" to "匯出備份檔", "狀態與進階" to "運作紀錄",
        )) {
            compose.onNodeWithText(title).performScrollTo().performClick(); compose.waitForIdle()
            compose.onAllNodesWithText(inside, substring = true).onFirst().performScrollTo().assertIsDisplayed(); shot("set-$title"); back()
        }
        compose.onAllNodesWithText("看圖處理", substring = true).onFirst().performScrollTo().performClick(); wait("設定教學"); shot("setup")
        compose.onNodeWithText("開關是灰色的，按不動？").performScrollTo().performClick(); compose.waitForIdle()
        compose.onNodeWithText("③ 回來再按", substring = true).performScrollTo().assertIsDisplayed(); shot("setup-grey")
    }

    @Test fun 用返回鍵離開教學後不再跳出來() {
        set { it.copy(setupDone = false) }
        compose.activityRule.scenario.onActivity { a ->
            MainActivity::class.java.getDeclaredMethod("onNewIntent", android.content.Intent::class.java).apply { isAccessible = true }
                .invoke(a, android.content.Intent(a.intent).putExtra(MainActivity.EXTRA_FILTER, "setup"))
        }
        wait("設定教學"); back(); wait("媽媽")
        assertTrue(app.settings.current.setupDone)
    }

    @Test fun 編輯資料會存檔() {
        openMore("王先生"); shot("sheet"); compose.onNodeWithText("✏️ 編輯資料").performClick(); wait("我取的名稱"); shot("edit")
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("王先生（買方）"); compose.onAllNodes(hasSetTextAction())[1].performTextInput("怕吵")
        compose.onNodeWithText("儲存").performScrollTo().performClick(); wait("📝 怕吵")
        val c = runBlocking { app.repository.get(KeyUtil.keyOf("wang"))!! }; assertEquals("王先生（買方）", c.shownName); assertEquals("這週六可以看屋嗎？", c.lastPreview)
    }

    private fun openMore(name: String) { compose.onNodeWithContentDescription("$name 更多").performScrollTo().performClick(); compose.waitForIdle() }

    @Test fun 刪除後可以復原() {
        edit("wang") { it.copy(note = "重要備註") }; wait("重要備註")
        openMore("王先生"); compose.onNodeWithText("🗑 刪除").performScrollTo().performClick(); wait("已刪除")
        compose.onNodeWithText("復原").performClick(); wait("重要備註")
        assertEquals("重要備註", runBlocking { app.repository.get(KeyUtil.keyOf("wang"))!!.note })
    }

    @Test fun 多選一次傳送() {
        fun long(name: String) { compose.onNode(hasText(name) and hasClickAction()).performSemantics() }
        long("媽媽"); wait("已選 1 個"); shot("select")
        compose.onNodeWithText("全選").performClick(); wait("已選 5 個"); compose.onNodeWithText("📣 一次傳送").performClick(); wait("傳給 5 個聊天室")
        compose.onAllNodes(hasSetTextAction()).onFirst().performTextInput("{稱呼}您好"); shot("broadcast")
        assertTrue("送出前就要標明", compose.onAllNodesWithText("同名，請個別回覆", substring = true).fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithText("送給 4 個聊天室").performScrollTo().performClick(); compose.onNodeWithText("全部送出").performClick(); compose.waitForIdle()
        val sent = org.robolectric.Shadows.shadowOf(app).broadcastIntents.filter { it.action == FakeLine.REPLY }
            .associate { it.getStringExtra("room") to android.app.RemoteInput.getResultsFromIntent(it)?.getCharSequence("k")?.toString() }
        assertEquals("媽媽您好", sent["mom"]); assertEquals("倉庫出貨群您好", sent["wh"])
        assertTrue("同名的不能亂送", "a" !in sent && "b" !in sent)
    }
    private fun androidx.compose.ui.test.SemanticsNodeInteraction.performSemantics() { fetchSemanticsNode().config[SemanticsActions.OnLongClick].action!!.invoke(); compose.waitForIdle() }

    @Test fun 各種主題都畫得出來() {
        for ((n, f) in listOf<Pair<String, (AppSettings) -> AppSettings>>(
            "contrast" to { it.copy(theme = Theme.CONTRAST) }, "red" to { it.copy(theme = Theme.RED) }, "dark" to { it.copy(theme = Theme.DARK) },
            "elder" to { JobPacks.of("退休長輩")!!.apply(it.copy(theme = Theme.LIGHT)) }, "compact" to { it.copy(compact = true, oneHand = true, travelZone = "Asia/Tokyo") },
            "anon" to { it.copy(anonymous = true) },
        )) { set { f(AppSettings(setupDone = true, autoCheckUpdate = false)) }; if (n != "anon") wait("媽媽"); shot("theme-$n") }
        assertTrue("匿名時不能出現名字", compose.onAllNodesWithText("媽媽", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue("匿名時不能出現訊息", compose.onAllNodesWithText("回來吃飯", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test fun 上鎖後要密碼() {
        com.kamaje122.kamaline.core.AppLock.unlocked.value = false
        set { it.copy(pinHash = com.kamaje122.kamaline.core.AppLock.hash("2580")) }; wait("已上鎖"); shot("lock")
        assertTrue(compose.onAllNodesWithText("媽媽", substring = true).fetchSemanticsNodes().isEmpty())
        compose.onNode(hasSetTextAction()).performTextInput("1111"); compose.onNodeWithText("解鎖").performClick(); wait("密碼不對")
        compose.onNode(hasSetTextAction()).performTextInput("2580"); compose.onNodeWithText("解鎖").performClick(); wait("媽媽")
    }
}
