package com.kamaje122.kamaline.parser

import android.app.Notification
import android.os.Bundle
import com.kamaje122.kamaline.util.KeyUtil

/** 解析後的聊天室資訊（不含 PendingIntent）。 */
data class ParsedChat(
    val key: String,
    val rawKey: String,
    val keySource: KeySource,
    val displayName: String,
    val preview: String?,
    val isGroup: Boolean,
)

enum class KeySource { SHORTCUT_ID, CONVERSATION_TITLE, TITLE }

/**
 * 純函式解析器：輸入通知的欄位，輸出 [ParsedChat]；不合條件回傳 null。
 * 不碰 PendingIntent，方便寫單元測試。
 */
object LineNotificationParser {
    const val LINE_PACKAGE = "jp.naver.line.android"

    fun parse(
        packageName: String,
        flags: Int,
        shortcutId: String?,
        extras: Bundle?,
        storePreview: Boolean = true,
        includeGroups: Boolean = true,
    ): ParsedChat? {
        if (packageName != LINE_PACKAGE) return null
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
        if (extras == null) return null

        val conversationTitle = extras.text(Notification.EXTRA_CONVERSATION_TITLE)
        val title = extras.text(Notification.EXTRA_TITLE)
        val isGroup = extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, false)

        if (isGroup && !includeGroups) return null

        // 聊天室 key 優先順序：shortcutId → conversationTitle → title
        val (raw, source) = when {
            !shortcutId.isNullOrBlank() -> shortcutId to KeySource.SHORTCUT_ID
            conversationTitle != null -> conversationTitle to KeySource.CONVERSATION_TITLE
            title != null -> title to KeySource.TITLE
            else -> return null
        }

        val displayName = conversationTitle ?: title ?: raw
        val preview = if (storePreview) extras.text(Notification.EXTRA_TEXT) else null

        return ParsedChat(
            key = KeyUtil.keyOf(raw),
            rawKey = raw,
            keySource = source,
            displayName = displayName,
            preview = preview,
            isGroup = isGroup,
        )
    }

    /** extras 裡的文字可能是 String 或 SpannableString，一律轉成去頭尾空白的 String。 */
    private fun Bundle.text(name: String): String? =
        getCharSequence(name)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
}
