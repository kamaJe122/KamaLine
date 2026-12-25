package com.kamaje122.kamaline.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ChatDao {
    @Query("SELECT * FROM chats ORDER BY lastSeenAt DESC")
    fun observeAll(): Flow<List<ChatEntity>>

    @Query("SELECT * FROM chats")
    suspend fun all(): List<ChatEntity>

    @Query("SELECT * FROM chats WHERE `key` = :key")
    suspend fun get(key: String): ChatEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ChatEntity)

    @Update
    suspend fun update(entity: ChatEntity)

    @Query("DELETE FROM chats WHERE `key` = :key")
    suspend fun delete(key: String)

    @Query("DELETE FROM chats")
    suspend fun deleteAll()

    @Query("UPDATE chats SET lastPreview = NULL WHERE lastSeenAt < :before")
    suspend fun clearPreviews(before: Long = Long.MAX_VALUE)

    @Query("SELECT * FROM aliases")
    suspend fun aliases(): List<AliasEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAlias(alias: AliasEntity)

    @Query("UPDATE aliases SET target = :to WHERE target = :from")
    suspend fun retarget(from: String, to: String)

    @Query("DELETE FROM aliases WHERE code = :code")
    suspend fun deleteAlias(code: String)

    @Query("DELETE FROM aliases")
    suspend fun deleteAliases()
}
