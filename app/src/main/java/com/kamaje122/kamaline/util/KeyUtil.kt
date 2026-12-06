package com.kamaje122.kamaline.util

import java.security.MessageDigest

/** 把聊天室原始識別值轉成短 key，給網址用。 */
object KeyUtil {
    const val KEY_LENGTH = 10
    private val KEY_REGEX = Regex("^[0-9a-f]{$KEY_LENGTH}$")

    /** SHA-1 後取前 10 碼（小寫十六進位）。 */
    fun keyOf(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(KEY_LENGTH)
    }

    /** 檢查從網址收到的 key 格式是否正確，避免奇怪的輸入。 */
    fun isValidKey(key: String?): Boolean = key != null && KEY_REGEX.matches(key)
}
