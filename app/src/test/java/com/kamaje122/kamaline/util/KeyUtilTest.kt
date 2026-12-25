package com.kamaje122.kamaline.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyUtilTest {

    @Test fun `key 是 SHA-1 前 10 碼`() {
        // sha1("abc") = a9993e364706816aba3e25717850c26c9cd0d89d
        assertEquals("a9993e3647", KeyUtil.keyOf("abc"))
    }

    @Test fun `中文名稱也能產生穩定 key`() {
        val a = KeyUtil.keyOf("王小明")
        assertEquals(a, KeyUtil.keyOf("王小明"))
        assertEquals(10, a.length)
        assertTrue(KeyUtil.isValidKey(a))
    }

    @Test fun `不同名稱 key 不同`() {
        assertNotEquals(KeyUtil.keyOf("王小明"), KeyUtil.keyOf("王小美"))
    }

    @Test fun `驗證 key 格式`() {
        assertFalse(KeyUtil.isValidKey(null))
        assertFalse(KeyUtil.isValidKey(""))
        assertFalse(KeyUtil.isValidKey("A9993E3647"))
        assertFalse(KeyUtil.isValidKey("ab")); assertFalse(KeyUtil.isValidKey("-abc")); assertTrue("自訂代號", KeyUtil.isValidKey("brand-a"))
        assertFalse(KeyUtil.isValidKey("a9993e3647'"))
        assertTrue(KeyUtil.isValidKey("a9993e3647"))
    }

    @Test fun `連結格式`() {
        assertEquals("kamaline://open?c=a9993e3647", LinkBuilder.openLink("a9993e3647"))
        assertEquals("kamaline://reply?c=a9993e3647", LinkBuilder.replyLink("a9993e3647"))
        assertEquals("https://kamaje122.github.io/KamaLine/#c=a9993e3647", LinkBuilder.webLink("a9993e3647"))
    }
}
