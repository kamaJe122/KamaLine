package com.kamaje122.kamaline.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chats ORDER BY lastSeenAt DESC")
    fun observeAll(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM chats WHERE `key` = :key")
    suspend fun get(key: String): ChatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ChatEntity)

    @Query("UPDATE chats SET entryBroken = :broken WHERE `key` = :key")
    suspend fun setBroken(key: String, broken: Boolean)

    @Query("UPDATE chats SET customName = :name WHERE `key` = :key")
    suspend fun rename(key: String, name: String?)

    @Query("DELETE FROM chats WHERE `key` = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM chats")
    suspend fun deleteAll()

    @Query("UPDATE chats SET lastPreview = NULL")
    suspend fun clearPreviews()
}
