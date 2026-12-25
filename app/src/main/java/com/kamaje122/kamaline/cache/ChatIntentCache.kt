package com.kamaje122.kamaline.cache

import android.app.PendingIntent
import android.app.RemoteInput
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 記憶體中的聊天室入口。PendingIntent 無法存進資料庫，所以放這裡（EntryKeeper 另外備一份）。 */
data class CachedChat(
    val contentIntent: PendingIntent?,
    val replyIntent: PendingIntent? = null,
    val replyInputs: List<RemoteInput> = emptyList(),
    val updatedAt: Long,
    /** 通知的位置（tag|id），用來分辨同名的兩個人 */
    val slot: String = "",
    val preview: String? = null,
)

object ChatIntentCache {
    private const val MAX_SAME_NAME = 5
    private val map = HashMap<String, List<CachedChat>>()
    private val _keys = MutableStateFlow<Set<String>>(emptySet())

    /** 目前有入口的 key，給 UI 顯示 🟢／🔴。 */
    val availableKeys: StateFlow<Set<String>> = _keys.asStateFlow()

    /**
     * 記住最新入口。
     * @param byName 只能用名字分辨：不同通知位置、不同入口的會各留一份，讓使用者選，不互相蓋掉。
     * @return 目前這個聊天室有幾個可能的入口
     */
    @Synchronized
    fun put(key: String, chat: CachedChat, byName: Boolean = false): Int {
        val list = map[key].orEmpty()
        val old = if (!byName) list.firstOrNull() else list.firstOrNull { it.slot == chat.slot }
            ?: list.firstOrNull { it.contentIntent != null && it.contentIntent == chat.contentIntent }
            ?: list.firstOrNull().takeIf { chat.contentIntent == null }
        // 新通知沒帶入口或回覆欄位時，保留舊的
        val merged = chat.copy(
            contentIntent = chat.contentIntent ?: old?.contentIntent,
            replyIntent = chat.replyIntent ?: old?.replyIntent,
            replyInputs = if (chat.replyIntent != null) chat.replyInputs else old?.replyInputs.orEmpty(),
        )
        val next = if (byName) (listOf(merged) + list.filter { it !== old }).take(MAX_SAME_NAME) else listOf(merged)
        map[key] = next
        publish()
        return next.count { it.contentIntent != null }
    }

    /** 開機後從 EntryKeeper 還原；已經有新的就不動。 */
    @Synchronized
    fun restore(saved: Map<String, List<CachedChat>>) {
        saved.forEach { (k, l) -> if (map[k].isNullOrEmpty() && l.isNotEmpty()) map[k] = l }
        publish()
    }

    @Synchronized fun get(key: String): CachedChat? = map[key]?.firstOrNull { it.contentIntent != null } ?: map[key]?.firstOrNull()
    @Synchronized fun candidates(key: String): List<CachedChat> = map[key].orEmpty().filter { it.contentIntent != null }
    @Synchronized fun snapshot(): Map<String, List<CachedChat>> = map.mapValues { (_, l) -> l.filter { it.contentIntent != null } }.filterValues { it.isNotEmpty() }

    @Synchronized fun remove(key: String) { map.remove(key); publish() }
    @Synchronized fun remove(key: String, one: CachedChat) {
        map[key] = map[key].orEmpty().filter { it !== one }; if (map[key].isNullOrEmpty()) map.remove(key); publish()
    }

    @Synchronized fun move(from: String, to: String) {
        val a = map.remove(from).orEmpty(); val b = map[to].orEmpty()
        val best = (a + b).maxByOrNull { it.updatedAt }
        if (best != null) map[to] = listOf(best)
        publish()
    }

    /** 使用者確認都是同一個人：只留最新的。 */
    @Synchronized fun collapse(key: String) { map[key]?.let { l -> map[key] = listOf(l.maxBy { it.updatedAt }) }; publish() }
    @Synchronized fun clear() { map.clear(); publish() }

    private fun publish() {
        _keys.value = map.filterValues { l -> l.any { it.contentIntent != null } }.keys.toSet()
    }
}
