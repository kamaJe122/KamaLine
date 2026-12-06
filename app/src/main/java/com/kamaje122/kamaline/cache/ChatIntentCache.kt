package com.kamaje122.kamaline.cache

import android.app.Notification
import android.app.PendingIntent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap

/** 記憶體中的聊天室入口。PendingIntent 無法存進資料庫，所以放這裡。 */
data class CachedChat(
    val contentIntent: PendingIntent?,
    val replyAction: Notification.Action?,
    val updatedAt: Long,
)

object ChatIntentCache {
    private val map = ConcurrentHashMap<String, CachedChat>()
    private val _keys = MutableStateFlow<Set<String>>(emptySet())

    /** 目前有入口的 key，給 UI 顯示 🟢／🔴。 */
    val availableKeys: StateFlow<Set<String>> = _keys.asStateFlow()

    fun put(key: String, chat: CachedChat) {
        val old = map[key]
        // 新通知若沒帶 replyAction，保留舊的
        map[key] = chat.copy(replyAction = chat.replyAction ?: old?.replyAction)
        publish()
    }

    fun get(key: String): CachedChat? = map[key]

    fun remove(key: String) {
        map.remove(key)
        publish()
    }

    fun clear() {
        map.clear()
        publish()
    }

    private fun publish() {
        _keys.value = map.filterValues { it.contentIntent != null }.keys.toSet()
    }
}
