package com.kamaje122.kamaline.parser

import android.app.Notification
import android.os.Bundle
import android.text.SpannableString
import com.kamaje122.kamaline.util.KeyUtil
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LineNotificationParserTest {

    private val line = LineNotificationParser.LINE_PACKAGE

    private fun extras(
        title: CharSequence? = null,
        text: CharSequence? = null,
        convTitle: CharSequence? = null,
        isGroup: Boolean = false,
    ) = Bundle().apply {
        title?.let { putCharSequence(Notification.EXTRA_TITLE, it) }
        text?.let { putCharSequence(Notification.EXTRA_TEXT, it) }
        convTitle?.let { putCharSequence(Notification.EXTRA_CONVERSATION_TITLE, it) }
        putBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, isGroup)
    }

    @Test fun `個人聊天：有 shortcutId 時用 shortcutId 當 key`() {
        val r = LineNotificationParser.parse(line, 0, "u1234abcd", extras(title = "王小明", text = "晚上吃什麼？"))!!
        assertEquals(KeyUtil.keyOf("u1234abcd"), r.key)
        assertEquals("u1234abcd", r.rawKey)
        assertEquals(KeySource.SHORTCUT_ID, r.keySource)
        assertEquals("王小明", r.displayName)
        assertEquals("晚上吃什麼？", r.preview)
        assertFalse(r.isGroup)
    }

    @Test fun `群組：沒有 shortcutId 時用 conversationTitle`() {
        val r = LineNotificationParser.parse(
            line, 0, null,
            extras(title = "家庭群組: 媽媽", text = "回家吃飯", convTitle = "家庭群組", isGroup = true),
        )!!
        assertEquals(KeyUtil.keyOf("家庭群組"), r.key)
        assertEquals(KeySource.CONVERSATION_TITLE, r.keySource)
        assertEquals("家庭群組", r.displayName)
        assertTrue(r.isGroup)
    }

    @Test fun `個人：沒有 shortcutId 也沒有 conversationTitle 時用 title`() {
        val r = LineNotificationParser.parse(line, 0, null, extras(title = SpannableString("陳大文"), text = "OK"))!!
        assertEquals(KeyUtil.keyOf("陳大文"), r.key)
        assertEquals(KeySource.TITLE, r.keySource)
        assertEquals("陳大文", r.displayName)
    }

    @Test fun `空白 shortcutId 視為沒有`() {
        val r = LineNotificationParser.parse(line, 0, "  ", extras(title = "陳大文"))!!
        assertEquals(KeySource.TITLE, r.keySource)
    }

    @Test fun `不是 LINE 的通知忽略`() {
        assertNull(LineNotificationParser.parse("com.example.other", 0, "x", extras(title = "A")))
    }

    @Test fun `群組摘要通知忽略`() {
        assertNull(LineNotificationParser.parse(line, Notification.FLAG_GROUP_SUMMARY, "x", extras(title = "A")))
    }

    @Test fun `沒有任何名稱時忽略`() {
        assertNull(LineNotificationParser.parse(line, 0, null, extras(text = "只有內容")))
        assertNull(LineNotificationParser.parse(line, 0, null, null))
    }

    @Test fun `關閉儲存預覽時不回傳內容`() {
        val r = LineNotificationParser.parse(line, 0, "s", extras(title = "A", text = "秘密"), storePreview = false)!!
        assertNull(r.preview)
    }

    @Test fun `只記錄個人時群組被過濾`() {
        assertNull(
            LineNotificationParser.parse(
                line, 0, "g", extras(title = "B", convTitle = "群", isGroup = true), includeGroups = false,
            )
        )
        // 個人聊天不受影響
        LineNotificationParser.parse(line, 0, "p", extras(title = "A"), includeGroups = false)!!
    }
}
