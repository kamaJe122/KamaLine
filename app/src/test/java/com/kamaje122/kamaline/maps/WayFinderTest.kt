package com.kamaje122.kamaline.maps

import android.Manifest
import android.graphics.Bitmap
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import android.view.View
import androidx.activity.compose.setContent
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import com.kamaje122.kamaline.KamaLineApp
import com.kamaje122.kamaline.data.AppSettings
import com.kamaje122.kamaline.data.Backup
import com.kamaje122.kamaline.permission.AppPermissions
import com.kamaje122.kamaline.permission.PermissionActivity
import com.kamaje122.kamaline.ui.BlankFields
import com.kamaje122.kamaline.ui.MapsKeyForm
import com.kamaje122.kamaline.ui.theme.KamaLineTheme
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * 從範本的空格查到分鐘填好；只有 Google 是假的。
 * 測試環境裡，對話視窗只要有輸入框就永遠等不到靜止，所以把視窗的內容放在一般畫面上測。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "zh-rTW-w400dp-h1100dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WayFinderTest {
    @get:Rule val compose = createAndroidComposeRule<PermissionActivity>()
    private val app: KamaLineApp get() = ApplicationProvider.getApplicationContext()
    private val maps get() = GoogleMaps(app)
    private lateinit var google: FakeMaps
    private val values = mutableStateMapOf("分鐘" to "5")

    @Before fun start() { google = FakeMaps(); app.settings.update { AppSettings(setupDone = true) } }
    @After fun close() { google.close(); app.appScope.cancel(); app.database.close() }

    private fun show(content: @Composable () -> Unit) {
        compose.runOnUiThread { compose.activity.setContent { KamaLineTheme { Surface { content() } } } }; compose.waitForIdle()
    }
    private fun showBlank(address: String = "") = show { BlankFields("約 [分鐘:5] 分鐘到", "王先生", address, values) }
    private fun shows(t: String) = compose.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun wait(t: String) {
        val end = System.currentTimeMillis() + 6000
        while (!shows(t)) {
            shadowOf(android.os.Looper.getMainLooper()).idle(); compose.waitForIdle(); Thread.sleep(10)
            assertTrue("等不到 $t", System.currentTimeMillis() < end)
        }
    }
    private fun tap(t: String) { compose.onNodeWithText(t, substring = true).performScrollTo().performClick(); compose.waitForIdle() }
    private fun field(label: String) = compose.onNode(hasSetTextAction() and hasText(label, substring = true))
    private fun shot(name: String) {
        val dir = System.getenv("KM_SHOTS") ?: return
        val v: View = compose.activity.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); compose.runOnUiThread { v.draw(android.graphics.Canvas(b)) }
        File(dir, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun 填地址查到分鐘() {
        maps.key = FakeMaps.KEY; maps.from = "新莊"; showBlank()
        tap("用 Google 地圖查車程"); field("要去哪裡").performTextInput("台北車站"); tap("機車"); tap("🔍 查車程")
        wait("機車 23 分鐘・9.8 公里（Google Maps）"); shot("way-after")
        assertTrue(shows("預覽：約 23 分鐘到")); assertEquals("23", values["分鐘"])
        val q = google.questions.single()
        assertEquals("新莊", q.getJSONObject("origin").getString("address")); assertEquals("TWO_WHEELER", q.getString("travelMode"))
        assertEquals("ROUTING_PREFERENCE_TRAFFIC_AWARE_OPTIMAL", q.getString("routingPreference"))
        assertEquals("下次記得交通方式", TravelMode.SCOOTER, maps.mode)
    }

    @Test fun 現在位置和對方的地址() {
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        val lm = shadowOf(app.getSystemService(LocationManager::class.java))
        lm.setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        lm.simulateLocation(Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 25.03361; longitude = 121.56452; accuracy = 10f; time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        })
        maps.key = FakeMaps.KEY; showBlank("新北市板橋區文化路一段 100 號")
        tap("用 Google 地圖查車程"); shot("way-before"); tap("用對方說的地址"); tap("🔍 查車程"); wait("開車 23 分鐘")
        val q = google.questions.single()
        assertEquals(25.03361, q.getJSONObject("origin").getJSONObject("latLng").getDouble("latitude"), 1e-6)
        assertEquals("新北市板橋區文化路一段 100 號", q.getJSONObject("destination").getString("address"))
        assertEquals("附近找店名", 121.56452, q.getJSONObject("locationBias").getDouble("longitude"), 1e-6)
    }

    @Test fun 按下去才問定位() {
        maps.key = FakeMaps.KEY; showBlank("文化路 1 號")
        tap("用 Google 地圖查車程"); tap("用對方說的地址")
        assertEquals("還沒按查車程，不能先問", null, shadowOf(compose.activity).lastRequestedPermission)
        tap("🔍 查車程")
        assertEquals(Here.PERMISSIONS, shadowOf(compose.activity).lastRequestedPermission.requestedPermissions.toList())
        assertTrue(google.questions.isEmpty())
    }

    @Test fun 查不到時照樣自己填() {
        maps.key = FakeMaps.KEY; maps.from = "新莊"; google.broken = true; showBlank()
        tap("用 Google 地圖查車程"); field("要去哪裡").performTextInput("台北車站"); tap("🔍 查車程"); wait("暫時沒有回應")
        assertTrue("預設的分鐘還在", shows("預覽：約 5 分鐘到"))
        field("分鐘").performTextReplacement("12"); wait("預覽：約 12 分鐘到")
    }

    @Test fun 金鑰試過才算數() {
        show { MapsKeyForm() }; shot("way-key")
        field("貼上金鑰").performTextInput("wrong"); tap("儲存並測試"); wait("金鑰不對")
        field("貼上金鑰").performTextReplacement(" ${FakeMaps.KEY} "); tap("儲存並測試"); wait("金鑰可以用")
        assertEquals(FakeMaps.KEY, maps.key)
        field("貼上金鑰").performTextReplacement(""); tap("移除金鑰"); wait("已移除金鑰"); assertFalse(maps.isReady)
    }

    @Test fun 金鑰不進備份_清除資料會一起刪() {
        maps.key = FakeMaps.KEY; maps.from = "我家地址"
        val file = Backup.export(runBlocking { app.repository.all() }, emptyList(), app.settings.current)
        assertFalse(FakeMaps.KEY in file); assertFalse("我家地址" in file)
        assertTrue("有金鑰才會問定位", AppPermissions.all(app).any { it.key == "location" })
        runBlocking { app.clearAll() }
        assertFalse(maps.isReady); assertEquals(GoogleMaps.HERE, maps.from)
        assertFalse(AppPermissions.all(app).any { it.key == "location" })
    }

    @Test fun 看得出哪些是地址() {
        assertEquals("台中市西區公益路 68 號 3 樓", GoogleMaps.addressIn("你好\n台中市西區公益路 68 號 3 樓"))
        assertEquals("文化路100號", GoogleMaps.addressIn("文化路100號"))
        listOf("多久會到？", "我在路上", "訂單 1234 還沒到", null).forEach { assertEquals("", GoogleMaps.addressIn(it)) }
    }
}
