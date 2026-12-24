package com.kamaje122.kamaline.persona

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Process
import android.service.notification.StatusBarNotification
import com.kamaje122.kamaline.parser.LineNotificationParser

/** 一則假的 LINE 訊息。sid = shortcutId；conv = 群組名稱 */
data class Msg(
    val name: String,
    val text: String,
    val sid: String? = null,
    val conv: String? = null,
    val group: Boolean = false,
    val reply: Boolean = true,
    val hasEntry: Boolean = true,
    val room: String = sid ?: conv ?: name,
)

/** 測試替身：做出跟 LINE 結構相同的通知，點下去會開 `fake.line.CHAT`。 */
object FakeLine {
    const val CHAT = "fake.line.CHAT"
    const val REPLY = "fake.line.REPLY"

    fun entry(ctx: Context, room: String): PendingIntent = PendingIntent.getActivity(
        ctx, room.hashCode(), Intent(CHAT).putExtra("room", room),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    fun sbn(ctx: Context, m: Msg, time: Long, flags: Int = 0): StatusBarNotification {
        val b = Notification.Builder(ctx, "m").setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(m.name).setContentText(m.text)
        if (m.hasEntry) b.setContentIntent(entry(ctx, m.room))
        m.sid?.let { b.setShortcutId(it) }
        if (m.reply) {
            val pi = PendingIntent.getBroadcast(
                ctx, m.room.hashCode(), Intent(REPLY).putExtra("room", m.room),
                PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            b.addAction(
                Notification.Action.Builder(Icon.createWithResource(ctx, android.R.drawable.ic_menu_send), "回覆", pi)
                    .addRemoteInput(RemoteInput.Builder("k").build()).build()
            )
        }
        val n = b.build()
        n.flags = n.flags or flags
        m.conv?.let { n.extras.putCharSequence(Notification.EXTRA_CONVERSATION_TITLE, it) }
        n.extras.putBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION, m.group)
        return StatusBarNotification(
            LineNotificationParser.LINE_PACKAGE, LineNotificationParser.LINE_PACKAGE,
            m.room.hashCode(), null, 10001, 1, 0, n, Process.myUserHandle(), time,
        )
    }
}
