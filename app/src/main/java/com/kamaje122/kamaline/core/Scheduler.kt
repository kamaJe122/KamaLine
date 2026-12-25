package com.kamaje122.kamaline.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import com.kamaje122.kamaline.KamaLineApp
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.data.ChatOrganizer
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.service.LineListenerService
import com.kamaje122.kamaline.util.PermissionUtil
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** 定時工作：晨報、檢查監聽服務還在不在、收起過期的聊天室。 */
object Scheduler {
    const val DAILY = "com.kamaje122.kamaline.DAILY"
    const val WATCH = "com.kamaje122.kamaline.WATCH"

    private fun pi(c: Context, action: String) = PendingIntent.getBroadcast(
        c, action.hashCode(), Intent(c, AlarmReceiver::class.java).setAction(action), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** mode：1 = 每天、2 = 每週一 */
    fun nextDaily(now: LocalDateTime, mode: Int, minute: Int): LocalDateTime {
        var t = now.toLocalDate().atStartOfDay().plusMinutes(minute.toLong())
        if (!t.isAfter(now)) t = t.plusDays(1)
        if (mode == 2) while (t.dayOfWeek != DayOfWeek.MONDAY) t = t.plusDays(1)
        return t
    }

    fun apply(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java) ?: return
        val s = c.km.settings.current
        am.cancel(pi(c, DAILY))
        if (s.dailyMode != 0) {
            val at = nextDaily(LocalDateTime.now(), s.dailyMode, s.dailyAt).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c, DAILY))
        }
        am.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME, android.os.SystemClock.elapsedRealtime() + 30 * 60_000L, 3 * 3_600_000L, pi(c, WATCH),
        )
    }

    suspend fun daily(app: KamaLineApp) {
        val s = app.settings.current
        val rows = Digest.rows(app.repository.all(), ChatIntentCache.availableKeys.value, s)
        val since = LocalDate.now().minusDays(if (s.dailyMode == 2) 7 else 1).atTime(20, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        Digest.build(rows, since) { app.nameOf(it, s) }?.let { Notifier.report(app, Notifier.ID_REPORT, it.title, it.body, it.filter) }
    }

    /** 監聽服務斷線就重連；重連不成功才提醒。順便做整理。 */
    suspend fun watch(app: KamaLineApp) {
        housekeeping(app)
        notifyLost(app, "有人暫時不能直接打開")
        if (!PermissionUtil.hasNotificationAccess(app) || LineListenerService.connected.value) return
        runCatching { NotificationListenerService.requestRebind(PermissionUtil.listenerComponent(app)) }
        delay(8_000)
        if (!LineListenerService.connected.value) Notifier.report(
            app, Notifier.ID_WATCHDOG, "KamaLine 被手機關掉了", "新的 LINE 訊息可能沒有記到。點這裡打開 KamaLine，照著「省電設定」調整就不會再發生。", "setup",
        )
    }

    suspend fun housekeeping(app: KamaLineApp) {
        val s = app.settings.current; val now = System.currentTimeMillis()
        val h = ChatOrganizer.housekeeping(app.repository.all(), s, now)
        h.archive.forEach { k -> app.repository.edit(k) { it.copy(archived = true) } }
        h.delete.forEach { app.deleteChat(it) }
        if (s.clearPreviewDays > 0) app.repository.clearPreviews(now - s.clearPreviewDays * ChatOrganizer.DAY)
    }

    /** 釘選或有預約的聊天室，入口不見時通知一次。 */
    suspend fun notifyLost(app: KamaLineApp, title: String) {
        val s = app.settings.current
        val keys = ChatIntentCache.availableKeys.value
        val lost = app.repository.all().filter { !it.archived && it.pinned && it.entryAt > 0 && it.key !in keys && !it.lostNotified }
        if (lost.isEmpty()) return
        Notifier.report(app, Notifier.ID_REPORT + 10, title, "這幾位要等對方再傳一次訊息才能直接打開：" + lost.joinToString("、") { app.nameOf(it, s) }, "lost")
        lost.forEach { c -> app.repository.edit(c.key) { it.copy(lostNotified = true) } }
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.km; val done = goAsync()
        app.appScope.launch {
            try {
                when (intent.action) {
                    Scheduler.DAILY -> { Scheduler.daily(app); Scheduler.apply(app) }
                    Scheduler.WATCH -> Scheduler.watch(app)
                    Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                        Scheduler.apply(app)
                        delay(6_000) // 等監聽服務連上、把通知欄掃完
                        app.surfaces.refreshNow()
                        Scheduler.notifyLost(app, if (intent.action == Intent.ACTION_BOOT_COMPLETED) "手機重開機了" else "KamaLine 更新完成")
                    }
                }
            } finally { done.finish() }
        }
    }
}
