package com.kamaje122.kamaline.core

import android.app.Notification
import android.graphics.Bitmap
import android.service.notification.StatusBarNotification
import android.util.Log
import com.kamaje122.kamaline.KamaLineApp
import com.kamaje122.kamaline.cache.CachedChat
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.data.MessageTraits
import com.kamaje122.kamaline.parser.KeySource
import com.kamaje122.kamaline.parser.LineNotificationParser
import com.kamaje122.kamaline.parser.MessageFilter
import com.kamaje122.kamaline.parser.ParsedChat
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

/** 收件匣：入口立刻放進記憶體，資料庫寫入排隊一則一則來，順序不會亂。 */
class Inbox(private val app: KamaLineApp) {
    private class Item(
        val chat: ParsedChat, val time: Long, val traits: MessageTraits, val hasEntry: Boolean,
        val identity: String, val avatar: Bitmap?, val live: Boolean,
    )

    /** 排隊的工作：寫入一則訊息，或把某個聊天室標成已讀 */
    private val queue = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    /** 這次啟動後處理了幾則，給「電力與狀態」頁看 */
    @Volatile var handled = 0; private set
    @Volatile var skipped = 0; private set

    init {
        app.appScope.launch {
            for (job in queue) runCatching { job() }.onFailure { Log.w(TAG, "寫入失敗", it) }
        }
    }

    /** @param live false 代表重新掃描舊通知，不發提醒 */
    fun accept(sbn: StatusBarNotification, live: Boolean) {
        if (sbn.packageName != LineNotificationParser.LINE_PACKAGE) return
        val n = sbn.notification ?: return
        val s = app.settings.current
        val parsed = LineNotificationParser.parse(sbn.packageName, n.flags, n.shortcutId, n.extras, true, s.includeGroups) ?: return
        if (s.filterNonChat && MessageFilter.isNonChat(parsed.displayName, parsed.preview, n.category, n.flags)) { skipped++; return }

        val byName = parsed.keySource != KeySource.SHORTCUT_ID
        val avatar = if (s.saveAvatars || byName) Avatars.bitmapOf(app, n.getLargeIcon()) else null
        val identity = if (byName) Avatars.identityOf(n, avatar, parsed.isGroup) else ""
        val key = app.repository.locate(parsed, identity)
        val reply = n.actions?.firstOrNull { !it.remoteInputs.isNullOrEmpty() }
        // 有人物代碼或頭像可以分辨時，同一個聊天室就確定是同一個人
        val count = ChatIntentCache.put(
            key,
            CachedChat(
                contentIntent = n.contentIntent, replyIntent = reply?.actionIntent, replyInputs = reply?.remoteInputs?.toList().orEmpty(),
                updatedAt = sbn.postTime, slot = "${sbn.tag}|${sbn.id}", preview = parsed.preview.takeIf { s.storePreview },
            ),
            byName = byName && identity.isEmpty() && s.sameNameWarn,
        )
        handled++
        val item =
            Item(
                parsed.copy(key = key), sbn.postTime,
                MessageTraits(
                    urgent = MessageFilter.hasUrgent(parsed.preview, s.urgentWords),
                    lowValue = MessageFilter.isLowValue(parsed.preview, s.lowWords),
                    ambiguous = count > 1, storePreview = s.storePreview,
                ),
                n.contentIntent != null, identity, avatar.takeIf { s.saveAvatars && !parsed.isGroup }, live,
            )
        queue.trySend { write(item) }
    }

    /** LINE 收掉通知代表已經讀過。 */
    fun read(sbn: StatusBarNotification) {
        val n = sbn.notification ?: return
        val parsed = LineNotificationParser.parse(sbn.packageName, n.flags, n.shortcutId, n.extras) ?: return
        val identity = if (parsed.keySource == KeySource.SHORTCUT_ID) "" else Avatars.identityOf(n, Avatars.bitmapOf(app, n.getLargeIcon()), parsed.isGroup)
        val key = app.repository.locate(parsed, identity)
        queue.trySend { app.repository.markOpened(key); Notifier.cancel(app, key); app.surfaces.refresh() }
    }

    private suspend fun write(i: Item) {
        val hide = app.settings.current.let { s -> s.folders.any { it.noPreview } && app.repository.get(i.chat.key)?.let { s.folder(it.folder)?.noPreview } == true }
        val traits = if (hide) i.traits.copy(storePreview = false) else i.traits
        val r = app.repository.recordNotification(i.chat, i.time, traits, i.hasEntry, i.identity)
        if (i.avatar != null && !r.chat.noPreview && r.isNew) Avatars.save(app, r.chat.key, i.avatar)
        if (r.chat.samePerson) ChatIntentCache.collapse(r.chat.key)
        if (i.live && r.isNew && !i.traits.lowValue) Notifier.onMessage(app, r.chat, i.traits.urgent, app.settings.current)
        EntryKeeper.schedule(app)
        app.surfaces.refresh()
    }

    private companion object { const val TAG = "KamaLine" }
}
