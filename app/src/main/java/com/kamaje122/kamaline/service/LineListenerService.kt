package com.kamaje122.kamaline.service

import android.app.Notification
import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.kamaje122.kamaline.cache.CachedChat
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.parser.LineNotificationParser
import kotlinx.coroutines.launch

/** 監聽 LINE 通知，快取每個聊天室的入口。 */
class LineListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        // 把目前還在通知欄的 LINE 通知重新掃一次
        try {
            activeNotifications?.forEach { handle(it) }
        } catch (e: Exception) {
            Log.w(TAG, "讀取現有通知失敗", e)
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        requestRebind(ComponentName(this, LineListenerService::class.java))
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        handle(sbn)
    }

    // onNotificationRemoved 刻意不覆寫：入口能用多久就用多久

    private fun handle(sbn: StatusBarNotification) {
        if (sbn.packageName != LineNotificationParser.LINE_PACKAGE) return
        val n = sbn.notification ?: return
        val settings = km.settings.current
        val parsed = LineNotificationParser.parse(
            packageName = sbn.packageName,
            flags = n.flags,
            shortcutId = n.shortcutId,
            extras = n.extras,
            storePreview = settings.storePreview,
            includeGroups = settings.includeGroups,
        ) ?: return

        ChatIntentCache.put(
            parsed.key,
            CachedChat(
                contentIntent = n.contentIntent,
                replyAction = findReplyAction(n),
                updatedAt = sbn.postTime,
            )
        )
        km.appScope.launch {
            km.repository.recordNotification(parsed, sbn.postTime)
        }
    }

    private fun findReplyAction(n: Notification): Notification.Action? =
        n.actions?.firstOrNull { !it.remoteInputs.isNullOrEmpty() }

    private companion object {
        const val TAG = "KamaLine"
    }
}
