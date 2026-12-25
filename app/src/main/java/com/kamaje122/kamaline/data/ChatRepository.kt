package com.kamaje122.kamaline.data

import com.kamaje122.kamaline.parser.KeySource
import com.kamaje122.kamaline.parser.ParsedChat
import com.kamaje122.kamaline.util.KeyUtil
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

/** 收到訊息時的附加判斷結果。 */
data class MessageTraits(
    val urgent: Boolean = false,
    /** 「收到」「早安」這類洗版訊息：不往上跳、不算未讀 */
    val lowValue: Boolean = false,
    val ambiguous: Boolean = false,
    val storePreview: Boolean = true,
)

/** 所有寫入都經過同一把鎖排隊，新訊息和使用者的修改不會互相蓋掉。 */
class ChatRepository(private val dao: ChatDao) {

    private val lock = Mutex()
    val chats: Flow<List<ChatEntity>> = dao.observeAll()

    // ── 連結代號 ──
    @Volatile private var aliasMap: ConcurrentHashMap<String, String>? = null

    private fun aliases(): ConcurrentHashMap<String, String> = aliasMap ?: synchronized(this) {
        aliasMap ?: ConcurrentHashMap<String, String>().also { m ->
            runBlocking { dao.aliases() }.forEach { m[it.code] = it.target }
            aliasMap = m
        }
    }

    /** 把連結代號換成聊天室 key；合併過的聊天室會一路找到最後那個。 */
    fun resolve(code: String): String {
        var c = code
        repeat(8) { c = aliases()[c] ?: return c }
        return c
    }

    private suspend fun link(code: String, target: String) {
        if (code == target || code.isEmpty()) return
        dao.putAlias(AliasEntity(code, target)); aliases()[code] = target
    }

    // ── 同名的人 ──
    private class Known(val identity: String, val key: String)
    @Volatile private var nameIndex: ConcurrentHashMap<String, List<Known>>? = null

    private fun names(): ConcurrentHashMap<String, List<Known>> = nameIndex ?: synchronized(this) {
        nameIndex ?: ConcurrentHashMap<String, List<Known>>().also { m ->
            runBlocking { dao.all() }.filter { it.byName }.groupBy { it.rawKey }
                .forEach { (raw, list) -> m[raw] = list.map { Known(it.identity, it.key) } }
            nameIndex = m
        }
    }

    /**
     * 這則通知屬於哪個聊天室。通知有識別碼時直接用；只有名字時，
     * 同名但特徵不同的人會分成兩個聊天室，不會混在一起。
     */
    @Synchronized
    fun locate(parsed: ParsedChat, identity: String = ""): String {
        if (parsed.keySource == KeySource.SHORTCUT_ID) return resolve(parsed.key)
        val known = names()[parsed.rawKey].orEmpty()
        val hit = known.firstOrNull { it.identity.isNotEmpty() && Identity.same(it.identity, identity) }
            ?: known.firstOrNull { it.identity.isEmpty() || identity.isEmpty() }
        if (hit != null) {
            if (hit.identity.isEmpty() && identity.isNotEmpty())
                names()[parsed.rawKey] = known.map { if (it === hit) Known(identity, hit.key) else it }
            return resolve(hit.key)
        }
        val key = if (known.isEmpty()) parsed.key else KeyUtil.keyOf(parsed.rawKey + "\u0000" + identity)
        names()[parsed.rawKey] = known + Known(identity, key)
        return resolve(key)
    }

    private fun forgetNames() { nameIndex = null }

    // ── 讀取 ──
    suspend fun get(key: String) = dao.get(key)
    suspend fun all() = dao.all()
    suspend fun allAliases() = dao.aliases()

    /** 收到新通知。回傳更新後的資料；同一則通知被重掃時不會重複計數。 */
    suspend fun recordNotification(
        parsed: ParsedChat, postTime: Long, traits: MessageTraits = MessageTraits(), hasEntry: Boolean = true,
        identity: String = "",
    ): RecordResult = lock.withLock {
        val key = resolve(parsed.key)
        val old = dao.get(key)
        val now = System.currentTimeMillis()
        val preview = parsed.preview.takeIf { traits.storePreview && old?.noPreview != true }
        if (old == null) {
            val byName = parsed.keySource != KeySource.SHORTCUT_ID
            val known = aliases().entries.firstOrNull { it.value == key && it.key.startsWith(RANDOM_PREFIX) }?.key
            val code = if (byName) known ?: (RANDOM_PREFIX + KeyUtil.randomCode()) else ""
            val e = ChatEntity(
                key = key, rawKey = parsed.rawKey, keySource = parsed.keySource.name, displayName = parsed.displayName,
                isGroup = parsed.isGroup, lastPreview = preview, lastSeenAt = postTime,
                unread = if (traits.lowValue) 0 else 1, todayCount = 1, todayDate = dayOf(postTime), urgent = traits.urgent,
                entryAt = if (hasEntry) now else 0, bumpAt = postTime, ambiguous = traits.ambiguous, linkCode = code, identity = identity,
            )
            dao.upsert(e); link(code, key)
            return@withLock RecordResult(e, isNew = true)
        }
        val code = old.linkCode.ifEmpty {
            if (old.byName) (RANDOM_PREFIX + KeyUtil.randomCode()).also { link(it, key) } else ""
        }
        val fresh = postTime > old.lastSeenAt
        // 連續好幾則一模一樣（例如一直傳早安圖）只算一則
        val repeated = parsed.preview != null && parsed.preview == old.lastPreview && old.unread > 0
        val day = dayOf(postTime)
        val e = old.copy(
            displayName = if (fresh || old.displayName.isEmpty()) parsed.displayName else old.displayName,
            isGroup = parsed.isGroup || old.isGroup,
            lastPreview = if (fresh || postTime == old.lastSeenAt) preview else old.lastPreview,
            lastSeenAt = maxOf(postTime, old.lastSeenAt),
            entryBroken = if (hasEntry) false else old.entryBroken,
            entryAt = if (hasEntry) now else old.entryAt,
            lostNotified = if (hasEntry) false else old.lostNotified,
            unread = if (fresh && !traits.lowValue && !repeated) old.unread + 1 else old.unread,
            todayCount = if (!fresh) old.todayCount else if (old.todayDate == day) old.todayCount + 1 else 1,
            todayDate = if (fresh) day else old.todayDate,
            urgent = old.urgent || (fresh && traits.urgent),
            bumpAt = if (fresh && !traits.lowValue) postTime else old.sortTime,
            ambiguous = old.ambiguous || traits.ambiguous,
            linkCode = code, identity = old.identity.ifEmpty { identity },
        )
        dao.update(e)
        RecordResult(e, isNew = fresh)
    }

    /** 使用者的修改一律走這裡：在鎖內讀最新資料再改，不會蓋掉剛進來的訊息。 */
    suspend fun edit(key: String, change: (ChatEntity) -> ChatEntity): ChatEntity? = lock.withLock {
        val old = dao.get(key) ?: return@withLock null
        change(old).copy(key = key).also { if (it != old) dao.update(it) }
    }

    suspend fun markBroken(key: String) = edit(key) { it.copy(entryBroken = true) }
    suspend fun rename(key: String, name: String?) = edit(key) { it.copy(customName = name?.trim()?.ifEmpty { null }) }
    suspend fun markOpened(key: String) = edit(key) { it.copy(unread = 0, urgent = false) }
    suspend fun markReplied(key: String, at: Long = System.currentTimeMillis()) = edit(key) {
        it.copy(unread = 0, urgent = false, lastRepliedAt = at, status = if (it.status == Status.REPLY) Status.NONE else it.status)
    }

    /** 自訂連結代號。回傳錯誤訊息，null 表示成功。 */
    suspend fun setSlug(key: String, slug: String): String? {
        val s = slug.trim().lowercase()
        if (s.isEmpty()) { edit(key) { it.copy(slug = "") }; return null }
        if (!KeyUtil.isValidSlug(s)) return "代號只能用英文、數字和 -，長度 3 到 32"
        val owner = resolve(s)
        if (owner != s && owner != key || (owner == s && dao.get(s) != null)) return "這個代號已經有人用了"
        lock.withLock { link(s, key) }
        edit(key) { it.copy(slug = s) }
        return null
    }

    /** 把 [from] 合併到 [into]（例如對方改了暱稱）。舊連結會自動指到新的。 */
    suspend fun merge(from: String, into: String) {
        if (from == into) return
        lock.withLock {
            val a = dao.get(from) ?: return
            val b = dao.get(into) ?: return
            dao.update(
                b.copy(
                    customName = b.customName ?: a.customName, note = b.note.ifEmpty { a.note },
                    tags = (b.tagList + a.tagList).distinct().joinToString(","), folder = b.folder.ifEmpty { a.folder },
                    color = if (b.color == 0) a.color else b.color, pinned = a.pinned || b.pinned,
                    birthday = b.birthday.ifEmpty { a.birthday }, phone = b.phone.ifEmpty { a.phone },
                    codeName = b.codeName.ifEmpty { a.codeName }, dueAt = maxOf(a.dueAt, b.dueAt),
                    noPreview = a.noPreview || b.noPreview, slug = b.slug.ifEmpty { a.slug },
                    unread = a.unread + b.unread,
                )
            )
            dao.retarget(from, into)
            aliases().entries.forEach { if (it.value == from) it.setValue(into) }
            link(from, into)
            dao.delete(from)
            forgetNames()
        }
    }

    /** 刪除後保留代號對照（不含姓名），對方再傳訊息時舊連結就會恢復。 */
    suspend fun delete(key: String) = lock.withLock { dao.delete(key) }
    suspend fun restore(entity: ChatEntity) = lock.withLock { dao.upsert(entity) }

    suspend fun deleteAll() = lock.withLock { dao.deleteAll(); dao.deleteAliases(); aliases().clear(); forgetNames() }
    suspend fun clearPreviews(before: Long = Long.MAX_VALUE) = lock.withLock { dao.clearPreviews(before) }

    /** 匯入備份：以備份中使用者填的資料為主，保留本機較新的訊息時間。 */
    suspend fun import(chats: List<ChatEntity>, aliasList: List<AliasEntity>) = lock.withLock {
        chats.forEach { c ->
            val old = dao.get(c.key)
            dao.upsert(
                if (old == null) c.copy(entryAt = 0, entryBroken = false)
                else c.copy(
                    lastSeenAt = maxOf(c.lastSeenAt, old.lastSeenAt), lastPreview = old.lastPreview ?: c.lastPreview,
                    entryAt = old.entryAt, entryBroken = old.entryBroken, unread = old.unread, bumpAt = maxOf(c.bumpAt, old.bumpAt),
                )
            )
        }
        aliasList.forEach { link(it.code, it.target) }
        forgetNames()
    }

    companion object {
        const val RANDOM_PREFIX = "r"
        fun dayOf(ms: Long): String = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    }
}

data class RecordResult(val chat: ChatEntity, val isNew: Boolean)

/** 只有名字可用時，拿來分辨「同名的兩個人」的特徵。 */
object Identity {
    /** p:人物代碼；a:頭像指紋（16 進位 64 位元） */
    fun same(a: String, b: String): Boolean = when {
        a == b -> true
        a.startsWith("a:") && b.startsWith("a:") -> runCatching {
            java.lang.Long.bitCount(a.drop(2).toULong(16).toLong() xor b.drop(2).toULong(16).toLong()) <= 6
        }.getOrDefault(false)
        a.take(2) != b.take(2) -> true // 特徵種類不同，無法比較，當成同一人
        else -> false
    }
}
