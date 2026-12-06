package com.kamaje122.kamaline.data

import com.kamaje122.kamaline.parser.ParsedChat
import kotlinx.coroutines.flow.Flow

class ChatRepository(private val dao: ChatDao) {

    val chats: Flow<List<ChatEntity>> = dao.observeAll()

    suspend fun get(key: String) = dao.get(key)

    /** 收到新通知：更新名稱／預覽／時間，保留自訂名稱，並解除「入口失效」。 */
    suspend fun recordNotification(parsed: ParsedChat, postTime: Long) {
        val old = dao.get(parsed.key)
        dao.upsert(
            ChatEntity(
                key = parsed.key,
                rawKey = parsed.rawKey,
                keySource = parsed.keySource.name,
                displayName = parsed.displayName,
                customName = old?.customName,
                isGroup = parsed.isGroup,
                lastPreview = parsed.preview,
                lastSeenAt = maxOf(postTime, old?.lastSeenAt ?: 0L),
                entryBroken = false,
            )
        )
    }

    suspend fun markBroken(key: String) = dao.setBroken(key, true)
    suspend fun rename(key: String, name: String?) = dao.rename(key, name?.trim()?.ifEmpty { null })
    suspend fun delete(key: String) = dao.delete(key)
    suspend fun deleteAll() = dao.deleteAll()
    suspend fun clearPreviews() = dao.clearPreviews()
}
