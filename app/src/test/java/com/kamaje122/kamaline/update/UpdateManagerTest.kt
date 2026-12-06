package com.kamaje122.kamaline.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UpdateManagerTest {

    @Test fun `從 tag 取出 versionCode`() {
        assertEquals(12, UpdateManager.versionCodeFromTag("v1.0.12"))
        assertNull(UpdateManager.versionCodeFromTag("latest"))
    }

    @Test fun `解析 GitHub Release JSON`() {
        val json = """
            {"tag_name":"v1.0.7","body":"修正錯誤","html_url":"https://github.com/x/y/releases/tag/v1.0.7",
             "assets":[{"name":"notes.txt","browser_download_url":"https://e/notes.txt"},
                       {"name":"KM-KamaLine-v1.0.7.apk","browser_download_url":"https://e/a.apk"}]}
        """.trimIndent()
        val info = UpdateManager.parseRelease(json)!!
        assertEquals(7, info.versionCode)
        assertEquals("1.0.7", info.versionName)
        assertEquals("https://e/a.apk", info.apkUrl)
    }

    @Test fun `沒有 APK 附件回傳 null`() {
        assertNull(UpdateManager.parseRelease("""{"tag_name":"v1.0.7","assets":[]}"""))
    }
}
