package com.kamaje122.kamaline.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.core.Scheduler
import com.kamaje122.kamaline.data.AppSettings
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.data.ChatOrganizer
import com.kamaje122.kamaline.data.ChatRow
import com.kamaje122.kamaline.data.Filter
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.update.UpdateInfo
import com.kamaje122.kamaline.update.UpdateState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** 首頁一次需要的資料。rows 為 null 代表還在載入。 */
data class HomeState(
    val rows: List<ChatRow>? = null,
    val total: Int = 0,
    val available: Int = 0,
    val waiting: Int = 0,
    val lost: Int = 0,
    val stale: Int = 0,
    val today: Int = 0,
    val archived: Int = 0,
    val hidden: Int = 0,
    val perFolder: Map<String, Int> = emptyMap(),
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    companion object {
        fun factory(app: Application) = viewModelFactory { initializer { MainViewModel(app) } }
    }

    private val km = app.km
    val settings: StateFlow<AppSettings> = km.settings.state
    val updateState = km.updater.state

    val query = MutableStateFlow("")
    val filter = MutableStateFlow<Filter>(Filter.All)
    val selected = MutableStateFlow<Set<String>>(emptySet())
    /** 剛刪除的聊天室，可以復原 */
    val undo = MutableStateFlow<List<ChatEntity>>(emptyList())

    /** 每分鐘重算一次，讓「放學後收起」「今天的預約」準時生效。 */
    private val tick = flow { while (true) { emit(Unit); delay(60_000) } }

    val chats: StateFlow<List<ChatEntity>> = km.repository.chats.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val home: StateFlow<HomeState> =
        combine(combine(km.repository.chats, tick) { c, _ -> c }, ChatIntentCache.availableKeys, settings, query, filter) { chats, keys, s, q, f ->
            val counts = chats.associate { it.key to ChatIntentCache.candidates(it.key).size }
            fun list(x: Filter) = ChatOrganizer.arrange(chats, keys, s, x, candidates = counts)
            val visible = list(Filter.All)
            val all = ChatOrganizer.arrange(chats, keys, s.copy(focusFolder = "", folders = emptyList()))
            HomeState(
                rows = if (q.isBlank() && f == Filter.All) visible else ChatOrganizer.arrange(chats, keys, s, f, q, candidates = counts),
                total = all.size, available = all.count { it.available }, waiting = list(Filter.Waiting).size, lost = list(Filter.Lost).size,
                stale = list(Filter.Stale).size, today = list(Filter.Today).size, archived = list(Filter.Archived).size, hidden = all.size - visible.size,
                perFolder = chats.filter { !it.archived && (s.includeGroups || !it.isGroup) }.groupingBy { it.folder }.eachCount(),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    init {
        if (settings.value.autoCheckUpdate) checkUpdate()
        viewModelScope.launch { runCatching { Scheduler.housekeeping(km) } }
    }

    fun set(change: (AppSettings) -> AppSettings) {
        val before = settings.value.theme
        km.settings.update(change)
        if (settings.value.theme != before) km.applyNightMode()
        km.surfaces.refresh()
    }

    /** 這些設定改了之後要重排定時工作。 */
    fun setSchedule(change: (AppSettings) -> AppSettings) {
        set(change)
        km.appScope.launch { Scheduler.apply(km); com.kamaje122.kamaline.core.EntryKeeper.save(km) }
    }

    fun edit(key: String, change: (ChatEntity) -> ChatEntity) {
        km.appScope.launch { km.repository.edit(key, change); km.surfaces.refresh() }
    }

    fun editAll(keys: Collection<String>, change: (ChatEntity) -> ChatEntity) {
        km.appScope.launch { keys.forEach { km.repository.edit(it, change) }; km.surfaces.refresh() }
    }

    /** 上移／下移：第一次使用時，把目前畫面的順序存成自訂順序。 */
    fun move(rows: List<ChatRow>, key: String, by: Int) {
        val order = rows.map { it.chat.key }.toMutableList()
        val i = order.indexOf(key); val j = (i + by).coerceIn(0, order.lastIndex)
        if (i < 0 || i == j) return
        order.add(j, order.removeAt(i))
        km.appScope.launch { order.forEachIndexed { n, k -> km.repository.edit(k) { it.copy(sortOrder = n + 1) } } }
    }

    fun delete(keys: Collection<String>) {
        km.appScope.launch {
            val gone = keys.mapNotNull { km.repository.get(it) }
            gone.forEach { km.deleteChat(it.key) }
            undo.value = gone
        }
    }

    /** 復原刪除：備註、分組、名稱都回來；入口要等下一則訊息。 */
    fun undoDelete() {
        val back = undo.value; undo.value = emptyList()
        km.appScope.launch { back.forEach { km.repository.restore(it); km.surfaces.enableShortcut(it) }; km.surfaces.refresh() }
    }

    fun merge(from: String, into: String) {
        km.appScope.launch {
            km.repository.merge(from, into); ChatIntentCache.move(from, into)
            km.surfaces.disableShortcut(from); km.surfaces.refresh()
        }
    }

    fun toggleSelect(key: String) { selected.value = selected.value.let { if (key in it) it - key else it + key } }

    fun checkUpdate() = viewModelScope.launch { km.updater.check(settings.value.betaUpdates) }
    fun downloadUpdate(info: UpdateInfo) = viewModelScope.launch {
        km.updater.markDownloading(info)
        val r = km.updater.download(info)
        if (r is UpdateState.ReadyToInstall) km.updater.install(r.file)
    }

    val folderNames: StateFlow<List<String>> = combine(settings, chats) { s, c ->
        (s.folders.map { it.name } + c.map { it.folder }.filter { it.isNotEmpty() }).distinct()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

}
