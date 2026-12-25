package com.kamaje122.kamaline.core

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.kamaje122.kamaline.R
import com.kamaje122.kamaline.data.Alert
import com.kamaje122.kamaline.data.AppSettings
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.data.ChatOrganizer
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.ui.MainActivity
import com.kamaje122.kamaline.ui.OpenChatActivity
import com.kamaje122.kamaline.util.LinkBuilder
import java.time.LocalDateTime
import java.util.concurrent.ConcurrentHashMap

/** KamaLine 自己發的通知：分組鈴聲、緊急提醒、入口失效、晨報。 */
object Notifier {
    const val CH_NORMAL = "km_normal"; const val CH_SPECIAL = "km_special"; const val CH_VIBRATE = "km_vibrate"
    const val CH_INSIST = "km_insist"; const val CH_QUIET = "km_quiet"; const val CH_REPORT = "km_report"; const val CH_KEEP = "km_keep"
    const val ID_KEEP = 1; const val ID_REPORT = 2; const val ID_WATCHDOG = 3

    fun allowed(c: Context) = NotificationManagerCompat.from(c).areNotificationsEnabled() &&
        (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)

    fun createChannels(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannelGroup(NotificationChannelGroup("msg", "聊天室提醒"))
        nm.createNotificationChannelGroup(NotificationChannelGroup("sys", "KamaLine 狀態"))
        fun ch(id: String, name: String, desc: String, imp: Int, group: String, edit: NotificationChannel.() -> Unit = {}) =
            nm.createNotificationChannel(NotificationChannel(id, name, imp).apply { description = desc; this.group = group; setShowBadge(false); edit() })
        val attr = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
        val alarm = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
        val high = NotificationManager.IMPORTANCE_HIGH
        ch(CH_NORMAL, "一般提示音", "分組設定為「一般提示音」時使用", NotificationManager.IMPORTANCE_DEFAULT, "msg")
        ch(CH_SPECIAL, "特別鈴聲", "分組或緊急關鍵字使用，可在這裡換鈴聲", high, "msg") {
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE), attr); enableVibration(true)
        }
        ch(CH_VIBRATE, "只震動", "不出聲，短短長震動", high, "msg") { setSound(null, null); enableVibration(true); vibrationPattern = longArrayOf(0, 120, 80, 120, 80, 500) }
        ch(CH_INSIST, "連續響鈴", "響到你點開或滑掉為止", high, "msg") {
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM), alarm); enableVibration(true); vibrationPattern = longArrayOf(0, 600, 300, 600)
        }
        ch(CH_QUIET, "靜音時段", "靜音時段收到的提醒，只放進通知欄", NotificationManager.IMPORTANCE_LOW, "msg")
        ch(CH_REPORT, "整理與失效提醒", "晨報、入口失效、服務中斷", NotificationManager.IMPORTANCE_DEFAULT, "sys")
        ch(CH_KEEP, "入口保持", "幫忙記住入口，也可以點它回到 KamaLine", NotificationManager.IMPORTANCE_MIN, "sys")
    }

    fun channelSettings(c: Context, id: String): Intent = Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName).putExtra(Settings.EXTRA_CHANNEL_ID, id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openIntent(c: Context, chat: ChatEntity): PendingIntent = PendingIntent.getActivity(
        c, chat.key.hashCode(),
        Intent(c, OpenChatActivity::class.java).setAction(Intent.ACTION_VIEW).setData(android.net.Uri.parse(LinkBuilder.openLink(chat.key)))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun homeIntent(c: Context, filter: String = ""): PendingIntent = PendingIntent.getActivity(
        c, 7000 + filter.hashCode(), Intent(c, MainActivity::class.java).putExtra(MainActivity.EXTRA_FILTER, filter)
            .setAction("home:$filter").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** 這個聊天室要用哪種提醒：緊急關鍵字 > 聊天室自己的 > 分組的。 */
    fun levelFor(chat: ChatEntity, urgentNow: Boolean, s: AppSettings, now: LocalDateTime = LocalDateTime.now()): Int = when {
        urgentNow && s.urgentAlert != Alert.NONE -> s.urgentAlert
        ChatOrganizer.muted(chat, s, now) -> Alert.NONE
        chat.alert != Alert.NONE -> chat.alert
        // 分組有設時段時，只在時段內出聲
        else -> s.folder(chat.folder)?.takeIf { ChatOrganizer.inWindow(it, now) }?.alert ?: Alert.NONE
    }

    private val live = ConcurrentHashMap.newKeySet<String>()

    fun onMessage(c: Context, chat: ChatEntity, urgentNow: Boolean, s: AppSettings, now: LocalDateTime = LocalDateTime.now()) {
        if (chat.archived && !urgentNow) return
        val level = levelFor(chat, urgentNow, s, now)
        if (level == Alert.NONE || !allowed(c)) return
        val quiet = s.quietStart >= 0 && s.quietEnd >= 0 && ChatOrganizer.inRange(s.quietStart, s.quietEnd, now.hour * 60 + now.minute)
        val channel = when {
            quiet && !urgentNow -> CH_QUIET
            level == Alert.SPECIAL -> CH_SPECIAL
            level == Alert.VIBRATE -> CH_VIBRATE
            level == Alert.INSIST -> CH_INSIST
            else -> CH_NORMAL
        }
        val name = c.km.nameOf(chat, s)
        val body = when {
            s.hidePreview || s.anonymous || chat.noPreview || chat.lastPreview == null -> if (urgentNow) "有緊急訊息" else "有新訊息"
            else -> chat.lastPreview
        }
        val b = NotificationCompat.Builder(c, channel).setSmallIcon(R.drawable.ic_stat)
            .setContentTitle((if (urgentNow) "🔴 " else "") + name).setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setLargeIcon(Avatars.badge(c, chat, name, Avatars.colorOf(chat, s.folder(chat.folder)?.color ?: 0), useAvatar = !s.anonymous))
            .setContentIntent(openIntent(c, chat)).setAutoCancel(true).setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setGroup("km_msg")
            .addAction(0, "打開", openIntent(c, chat))
        // 沒有空格的範本可以直接從通知（或手錶）送出
        Templates.forMonth(s.templates, now.monthValue).filter { Templates.blanks(it).isEmpty() }.take(2).forEach { t ->
            b.addAction(0, Templates.fill(t, name, now), QuickSendReceiver.pending(c, chat.key, t))
        }
        val n = b.build()
        if (level == Alert.INSIST && !(quiet && !urgentNow)) n.flags = n.flags or Notification.FLAG_INSISTENT
        runCatching { NotificationManagerCompat.from(c).notify(chat.key, 100, n) }
        live += chat.key
    }

    fun cancel(c: Context, key: String) { if (live.remove(key)) NotificationManagerCompat.from(c).cancel(key, 100) }

    fun report(c: Context, id: Int, title: String, body: String, filter: String = "") {
        if (!allowed(c)) return
        val n = NotificationCompat.Builder(c, CH_REPORT).setSmallIcon(R.drawable.ic_stat).setContentTitle(title)
            .setContentText(body.lineSequence().first()).setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(homeIntent(c, filter)).setAutoCancel(true).setVisibility(NotificationCompat.VISIBILITY_PRIVATE).build()
        runCatching { NotificationManagerCompat.from(c).notify(id, n) }
    }
}
