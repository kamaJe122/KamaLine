package com.kamaje122.kamaline.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.update.UpdateInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ChatRow(val chat: ChatEntity, val available: Boolean)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val km = app.km
    val settings = km.settings.state
    val updateState = km.updater.state

    val query = MutableStateFlow("")

    private val allRows: StateFlow<List<ChatRow>> =
        combine(km.repository.chats, ChatIntentCache.availableKeys) { chats, keys ->
            chats.map { ChatRow(it, it.key in keys && !it.entryBroken) }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val rows: StateFlow<List<ChatRow>> =
        combine(allRows, query) { rows, q ->
            if (q.isBlank()) rows
            else rows.filter {
                it.chat.shownName.contains(q.trim(), ignoreCase = true) ||
                    it.chat.displayName.contains(q.trim(), ignoreCase = true)
            }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val totals: StateFlow<Pair<Int, Int>> =
        combine(allRows, ChatIntentCache.availableKeys) { rows, _ ->
            rows.size to rows.count { it.available }
        }.stateIn(viewModelScope, SharingStarted.Eagerly, 0 to 0)

    init {
        if (km.settings.current.autoCheckUpdate) checkUpdate()
    }

    fun rename(key: String, name: String) = viewModelScope.launch { km.repository.rename(key, name) }
    fun delete(key: String) = viewModelScope.launch {
        km.repository.delete(key)
        ChatIntentCache.remove(key)
    }

    fun setStorePreview(v: Boolean) {
        km.settings.setStorePreview(v)
        if (!v) viewModelScope.launch { km.repository.clearPreviews() }
    }
    fun setIncludeGroups(v: Boolean) = km.settings.setIncludeGroups(v)
    fun setAutoCheckUpdate(v: Boolean) = km.settings.setAutoCheckUpdate(v)

    fun clearAll() = viewModelScope.launch {
        km.repository.deleteAll()
        ChatIntentCache.clear()
    }

    fun checkUpdate() = viewModelScope.launch { km.updater.check() }
    fun downloadUpdate(info: UpdateInfo) = viewModelScope.launch {
        km.updater.markDownloading(info)
        km.updater.download(info)
    }
}
