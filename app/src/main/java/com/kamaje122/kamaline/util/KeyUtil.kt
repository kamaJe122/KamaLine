package com.kamaje122.kamaline.util

import java.security.MessageDigest
import java.security.SecureRandom

/** 聊天室代號：把原始識別值轉成短 key，並檢查網址帶進來的代號。 */
object KeyUtil {
    const val KEY_LENGTH = 10
    private val SLUG = Regex("^[a-z0-9][a-z0-9-]{1,30}[a-z0-9]$")
    private const val ALPHABET = "abcdefghjkmnpqrstuvwxyz23456789"
    private val random = SecureRandom()

    /** SHA-1 後取前 10 碼（小寫十六進位）。 */
    fun keyOf(raw: String): String {
        val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(KEY_LENGTH)
    }

    /** 隨機代號，無法從姓名反推。 */
    fun randomCode(length: Int = 11): String =
        (1..length).map { ALPHABET[random.nextInt(ALPHABET.length)] }.joinToString("")

    fun isValidSlug(s: String?): Boolean = s != null && SLUG.matches(s)

    /** 檢查從網址收到的代號格式是否正確（舊的 10 碼 key 也符合）。 */
    fun isValidKey(key: String?): Boolean = isValidSlug(key)
}
