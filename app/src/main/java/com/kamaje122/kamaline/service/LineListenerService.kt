package com.kamaje122.kamaline.service

import android.content.ComponentName
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import com.kamaje122.kamaline.km
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 監聽 LINE 通知，把每個聊天室的入口交給收件匣。 */
class LineListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        // 把目前還在通知欄的 LINE 通知重新掃一次（舊的先，最新的最後）
        try {
            activeNotifications?.sortedBy { it.postTime }?.forEach { km.inbox.accept(it, live = false) }
        } catch (e: Exception) {
            Log.w("KamaLine", "讀取現有通知失敗", e)
        }
        _connected.value = true
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _connected.value = false
        requestRebind(ComponentName(this, LineListenerService::class.java))
    }

    override fun onDestroy() { _connected.value = false; super.onDestroy() }

    override fun onNotificationPosted(sbn: StatusBarNotification) = km.inbox.accept(sbn, live = true)

    // onNotificationRemoved 刻意不覆寫：入口能用多久就用多久

    companion object {
        private val _connected = MutableStateFlow(false)
        /** 系統目前有沒有把通知交給 KamaLine */
        val connected: StateFlow<Boolean> = _connected
    }
}
