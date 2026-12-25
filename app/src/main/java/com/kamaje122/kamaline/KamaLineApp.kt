package com.kamaje122.kamaline

import android.app.Application
import android.content.Context
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.core.Avatars
import com.kamaje122.kamaline.core.EntryKeeper
import com.kamaje122.kamaline.core.Inbox
import com.kamaje122.kamaline.core.Notifier
import com.kamaje122.kamaline.core.Scheduler
import com.kamaje122.kamaline.core.Surfaces
import com.kamaje122.kamaline.data.AppDatabase
import com.kamaje122.kamaline.data.AppSettings
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.data.ChatRepository
import com.kamaje122.kamaline.data.SettingsStore
import com.kamaje122.kamaline.update.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** 簡單的手動相依注入（DI）容器。 */
class KamaLineApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database by lazy { AppDatabase.create(this) }
    val repository by lazy { ChatRepository(database.chatDao()) }
    val settings by lazy { SettingsStore(this) }
    val updater by lazy { UpdateManager(this) }
    val inbox by lazy { Inbox(this) }
    val surfaces by lazy { Surfaces(this) }

    override fun onCreate() {
        super.onCreate()
        Notifier.createChannels(this)
        // 被系統收掉後重新啟動：先把入口拿回來，連結才能馬上用
        EntryKeeper.restore(this)
        appScope.launch { runCatching { Scheduler.apply(this@KamaLineApp) } }
    }

    /** 畫面上顯示的名稱；匿名模式只顯示代號。 */
    fun nameOf(chat: ChatEntity, s: AppSettings = settings.current): String = when {
        !s.anonymous -> chat.shownName
        chat.codeName.isNotBlank() -> chat.codeName
        else -> "代號 " + chat.key.takeLast(4).uppercase()
    }

    /** 刪除聊天室：資料、入口、頭像、通知、桌面捷徑一起處理。 */
    suspend fun deleteChat(key: String) {
        repository.delete(key)
        ChatIntentCache.remove(key)
        Avatars.delete(this, key)
        Notifier.cancel(this, key)
        surfaces.disableShortcut(key)
        surfaces.refresh()
    }

    suspend fun clearAll() {
        val keys = repository.all().map { it.key }
        repository.deleteAll()
        ChatIntentCache.clear()
        Avatars.deleteAll(this)
        keys.forEach { Notifier.cancel(this, it); surfaces.disableShortcut(it) }
        EntryKeeper.save(this)
        surfaces.refresh()
    }
}

val Context.km: KamaLineApp get() = applicationContext as KamaLineApp
