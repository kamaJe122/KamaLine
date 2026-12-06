package com.kamaje122.kamaline

import android.app.Application
import android.content.Context
import com.kamaje122.kamaline.data.AppDatabase
import com.kamaje122.kamaline.data.ChatRepository
import com.kamaje122.kamaline.data.SettingsStore
import com.kamaje122.kamaline.update.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** 簡單的手動相依注入（DI）容器。 */
class KamaLineApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val database by lazy { AppDatabase.create(this) }
    val repository by lazy { ChatRepository(database.chatDao()) }
    val settings by lazy { SettingsStore(this) }
    val updater by lazy { UpdateManager(this) }
}

val Context.km: KamaLineApp get() = applicationContext as KamaLineApp
