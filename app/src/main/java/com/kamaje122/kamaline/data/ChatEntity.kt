package com.kamaje122.kamaline.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "chats")
data class ChatEntity(
    @PrimaryKey val key: String,
    /** 原始識別值（shortcutId／群組名／人名），方便除錯 */
    val rawKey: String,
    val keySource: String,
    /** 通知上的名稱 */
    val displayName: String,
    /** 使用者自訂名稱，有值時優先顯示 */
    val customName: String? = null,
    val isGroup: Boolean,
    val lastPreview: String?,
    val lastSeenAt: Long,
    /** 入口失效（點連結時發現 PendingIntent 不能用） */
    val entryBroken: Boolean = false,
) {
    val shownName: String get() = customName?.takeIf { it.isNotBlank() } ?: displayName
}
