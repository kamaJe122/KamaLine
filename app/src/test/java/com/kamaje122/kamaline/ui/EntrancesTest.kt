package com.kamaje122.kamaline.ui

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.kamaje122.kamaline.KamaLineApp
import com.kamaje122.kamaline.R
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.data.AppSettings
import com.kamaje122.kamaline.persona.FakeLine
import com.kamaje122.kamaline.persona.Msg
import com.kamaje122.kamaline.service.LineListenerService
import com.kamaje122.kamaline.util.KeyUtil
import com.kamaje122.kamaline.widget.ChatWidget
import com.kamaje122.kamaline.widget.KmTileService
import com.kamaje122.kamaline.widget.WidgetSource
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
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** 主畫面以外的入口：大按鈕模式、桌面小工具、快速設定磚。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rTW-w400dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class EntrancesTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val app: KamaLineApp get() = ApplicationProvider.getApplicationContext()

    @Before fun seed() {
        ChatIntentCache.clear(); app.settings.update { AppSettings(setupDone = true) }
        val svc = Robolectric.buildService(LineListenerService::class.java).create().get()
        listOf(Msg("女兒", "爸，到家了嗎", "a"), Msg("孫女", "阿公早安", "b"), Msg("老同學", "週日泡茶", "c"), Msg("里長", "停水通知", "d"))
            .forEachIndexed { i, m -> svc.onNotificationPosted(FakeLine.sbn(app, m, 1000L + i)) }
        val end = System.currentTimeMillis() + 5000
        while (runBlocking { app.repository.all() }.size < 4 && System.currentTimeMillis() < end) Thread.sleep(10)
        runBlocking { listOf("a", "b", "c", "d").forEach { k -> app.repository.edit(KeyUtil.keyOf(k)) { it.copy(pinned = true) } } }
    }
    @After fun close() { app.appScope.cancel(); app.database.close() }

    private fun save(v: View, name: String) {
        val dir = System.getenv("KM_SHOTS") ?: return
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(android.graphics.Canvas(b))
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun texts(v: View): List<String> = when (v) {
        is TextView -> if (v.visibility == View.VISIBLE) listOf(v.text.toString()) else emptyList()
        is ViewGroup -> if (v.visibility == View.VISIBLE) (0 until v.childCount).flatMap { texts(v.getChildAt(it)) } else emptyList()
        else -> emptyList()
    }
    private fun waitText(t: String) {
        val end = System.currentTimeMillis() + 6000
        while (compose.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isEmpty()) {
            shadowOf(android.os.Looper.getMainLooper()).idle(); compose.waitForIdle(); Thread.sleep(10)
            assertTrue("等不到 $t", System.currentTimeMillis() < end)
        }
    }

    @Test fun 大按鈕一按就打開聊天室() {
        ActivityScenario.launch<BigButtonActivity>(Intent(app, BigButtonActivity::class.java)).use { sc ->
            waitText("女兒"); waitText("里長")
            sc.onActivity { save(it.window.decorView, "bigbuttons") }
            compose.onNodeWithText("孫女").performClick(); compose.waitForIdle()
            sc.onActivity { a -> assertTrue(a.intent != null) }
            val next = shadowOf(app).nextStartedActivity
            assertEquals("b", next.getStringExtra("room") ?: next.data?.getQueryParameter("c").let { if (it == KeyUtil.keyOf("b")) "b" else it })
        }
    }

    @Test fun 小工具顯示釘選的人和新訊息數() {
        val mgr = AppWidgetManager.getInstance(app); val id = shadowOf(mgr).createWidget(ChatWidget::class.java, R.layout.widget_chats)
        mgr.updateAppWidgetOptions(id, android.os.Bundle().apply { putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 220) })
        runBlocking { ChatWidget.render(app, mgr, id) }
        val v = shadowOf(mgr).getViewFor(id); val t = texts(v)
        assertEquals("每個人只出現一次：$t", listOf(1, 1, 1, 1), listOf("女兒", "孫女", "老同學", "里長").map { n -> t.count { it == n } }); assertTrue("$t", "4 個聊天室有新訊息" in t)
        v.measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(560, View.MeasureSpec.EXACTLY)); v.layout(0, 0, 720, 560); save(v, "widget")
        // 只放一個人，加一顆快速回報鍵
        ChatWidget.save(app, id, "c:${KeyUtil.keyOf("a")}", "平安"); runBlocking { ChatWidget.render(app, mgr, id) }
        val one = texts(shadowOf(mgr).getViewFor(id)); assertTrue("$one", "女兒" in one && one.any { "平安" in it } && "孫女" !in one)
        ChatWidget.save(app, id, WidgetSource.FIRST, ""); runBlocking { ChatWidget.render(app, mgr, id) }
    }

    @Test fun 快速設定磚按一下直接回報() {
        app.settings.update { it.copy(tileKey = KeyUtil.keyOf("a"), tileText = "{稱呼}，我平安") }
        val tile = Robolectric.buildService(KmTileService::class.java).create().get(); tile.onClick()
        val end = System.currentTimeMillis() + 3000
        fun sent() = shadowOf(app).broadcastIntents.lastOrNull { it.action == FakeLine.REPLY }
        while (sent() == null && System.currentTimeMillis() < end) { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(10) }
        assertEquals("女兒，我平安", android.app.RemoteInput.getResultsFromIntent(sent()!!).getCharSequence("k").toString())
        assertEquals("不能打開畫面", null, shadowOf(app).nextStartedActivity)
    }
}
