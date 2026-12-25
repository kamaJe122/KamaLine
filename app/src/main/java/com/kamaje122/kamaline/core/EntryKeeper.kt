package com.kamaje122.kamaline.core

import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.os.Bundle
import android.os.Parcelable
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.kamaje122.kamaline.R
import com.kamaje122.kamaline.cache.CachedChat
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.km
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 入口保持：PendingIntent 不能存檔，但可以放在自己的常駐通知裡。
 * App 被系統收掉後，下次啟動就從這則通知把入口拿回來。
 * 限制：重新開機或把通知滑掉後就沒有了，這是 Android 的規定。
 */
object EntryKeeper {
    private const val EXTRA = "km_entries"
    private const val MAX = 150
    private var job: Job? = null

    @Synchronized
    fun schedule(c: Context) {
        val app = c.km
        if (job?.isActive == true) return
        job = app.appScope.launch { delay(1_500); save(app) }
    }

    fun save(c: Context) {
        val nm = NotificationManagerCompat.from(c)
        if (!c.km.settings.current.keepEntries) { nm.cancel(Notifier.ID_KEEP); return }
        if (!Notifier.allowed(c)) return
        val entries = ChatIntentCache.snapshot().filterValues { it.contentIntent != null }.entries
            .sortedByDescending { it.value.updatedAt }.take(MAX)
        if (entries.isEmpty()) { nm.cancel(Notifier.ID_KEEP); return }
        val list = ArrayList<Bundle>(entries.map { (k, v) ->
            Bundle().apply {
                putString("k", k); putParcelable("c", v.contentIntent); putParcelable("r", v.replyIntent)
                putParcelableArray("i", v.replyInputs.toTypedArray()); putLong("t", v.updatedAt)
            }
        })
        val n = NotificationCompat.Builder(c, Notifier.CH_KEEP).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle("記住 ${entries.size} 個聊天室入口").setContentText("點這裡回到 KamaLine")
            .setContentIntent(Notifier.homeIntent(c)).setOngoing(true).setSilent(true).setShowWhen(false)
            .setLocalOnly(true).addExtras(Bundle().apply { putParcelableArrayList(EXTRA, list) }).build()
        runCatching { nm.notify(Notifier.ID_KEEP, n) }.onFailure { Log.w("KamaLine", "入口保持失敗", it) }
    }

    /** @return 還原了幾個入口 */
    @Suppress("DEPRECATION")
    fun restore(c: Context): Int = runCatching {
        val n = c.getSystemService(NotificationManager::class.java).activeNotifications
            .firstOrNull { it.id == Notifier.ID_KEEP && it.tag == null }?.notification ?: return 0
        val list = n.extras.getParcelableArrayList<Bundle>(EXTRA) ?: return 0
        list.forEach { b ->
            ChatIntentCache.restore(
                b.getString("k")!!,
                CachedChat(
                    contentIntent = b.getParcelable<Parcelable>("c") as? PendingIntent,
                    replyIntent = b.getParcelable<Parcelable>("r") as? PendingIntent,
                    replyInputs = b.getParcelableArray("i")?.filterIsInstance<RemoteInput>().orEmpty(),
                    updatedAt = b.getLong("t"),
                )
            )
        }
        list.size
    }.getOrDefault(0)
}
