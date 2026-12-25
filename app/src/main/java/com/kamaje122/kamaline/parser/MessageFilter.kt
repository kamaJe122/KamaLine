package com.kamaje122.kamaline.parser

import android.app.Notification
import java.text.Normalizer

/** 判斷「是不是聊天訊息」「是不是洗版」「有沒有緊急關鍵字」。全部是純函式。 */
object MessageFilter {
    private val SYSTEM_TITLES = setOf(
        "line", "line pay", "line錢包", "line wallet", "line bank", "line購物", "line today", "line voom", "line keep", "keep筆記",
    )
    private val CALL = Regex(
        "(LINE ?通話|語音通話|視訊通話|群組通話|來電|未接來電|撥打中|通話中|incoming (voice|video)? ?call|missed call|voice call|video call)",
        RegexOption.IGNORE_CASE,
    )
    private val NON_CHAT_CATEGORY = setOf(
        Notification.CATEGORY_CALL, Notification.CATEGORY_PROGRESS, Notification.CATEGORY_SERVICE,
        Notification.CATEGORY_TRANSPORT, Notification.CATEGORY_SYSTEM,
    )

    /** 來電、LINE Pay、備份進度這類通知不當成聊天室。 */
    fun isNonChat(title: String?, text: String?, category: String?, flags: Int): Boolean {
        if (category in NON_CHAT_CATEGORY) return true
        if (flags and (Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE) != 0) return true
        if (title != null && fold(title) in SYSTEM_TITLES) return true
        // 只有很短的「LINE通話來電…」才算，避免誤擋「剛剛沒接到你的來電不好意思」
        val t = text?.trim().orEmpty()
        return t.length <= 16 && CALL.find(t)?.let { it.range.first <= 4 } == true && t.none { it in "，。？！?!" }
    }

    /** 整則訊息就是「收到」「早安」之類，或只有貼圖／表情。 */
    fun isLowValue(text: String?, words: List<String>): Boolean {
        val t = fold(text ?: return false).trim('!', '.', '~', '。', '～', ' ')
        if (t.isEmpty()) return true
        if (t.none { it.isLetterOrDigit() }) return true
        val body = t.filter { it.isLetterOrDigit() || it == ' ' }.trim()
        return words.any { val w = fold(it); w.isNotEmpty() && (body == w || (body.startsWith(w) && body.length <= w.length + 2)) }
    }

    fun hasUrgent(text: String?, words: List<String>): Boolean {
        val t = fold(text ?: return false)
        return words.any { val w = fold(it); w.isNotEmpty() && w in t }
    }

    /** 全形轉半形、大寫轉小寫，搜尋和比對都用它。 */
    fun fold(s: String): String = Normalizer.normalize(s, Normalizer.Form.NFKC).lowercase().trim()
}
