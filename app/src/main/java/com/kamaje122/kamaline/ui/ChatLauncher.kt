package com.kamaje122.kamaline.ui

import android.app.Activity
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.kamaje122.kamaline.cache.CachedChat
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.core.Notifier
import com.kamaje122.kamaline.core.Speaker
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.parser.LineNotificationParser
import kotlinx.coroutines.launch

/** 真正把聊天室入口送出去。失敗時絕不打開 LINE，交給畫面詢問使用者。 */
object ChatLauncher {

    /** @return true 代表成功進入聊天室 */
    fun send(activity: Activity, key: String, chat: ChatEntity?, chosen: CachedChat? = null): Boolean {
        val entry = chosen ?: ChatIntentCache.get(key)
        val pending = entry?.contentIntent ?: return false
        return try {
            val opts = ActivityOptions.makeBasic().apply {
                if (Build.VERSION.SDK_INT >= 34) {
                    // Android 14+ 必須明確允許，否則會被背景啟動限制擋掉
                    @Suppress("DEPRECATION")
                    pendingIntentBackgroundActivityStartMode = ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                }
            }
            pending.send(activity, 0, null, null, null, null, opts.toBundle())
            val app = activity.km
            app.appScope.launch { app.repository.markOpened(key); app.surfaces.refresh() }
            Notifier.cancel(app, key)
            if (app.settings.current.speakOnOpen && chat != null) Speaker.say(app, app.nameOf(chat))
            true
        } catch (e: PendingIntent.CanceledException) {
            ChatIntentCache.remove(key, entry)
            activity.km.appScope.launch { activity.km.repository.markBroken(key) }
            false
        }
    }

    /**
     * 打開 LINE 的首頁。用重新開始的方式，LINE 不會停在上次看的那間聊天室。
     * 只有使用者自己按下按鈕才會呼叫。
     */
    fun openLineHome(activity: Activity) {
        val i = activity.packageManager.getLaunchIntentForPackage(LineNotificationParser.LINE_PACKAGE)
        val component = i?.component
        if (component == null) { Toast.makeText(activity.applicationContext, "找不到 LINE，請確認已安裝", Toast.LENGTH_LONG).show(); return }
        runCatching { activity.startActivity(Intent.makeRestartActivityTask(component)) }
    }

    fun dial(activity: Activity, phone: String) {
        runCatching { activity.startActivity(Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", phone, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { Toast.makeText(activity.applicationContext, "這支裝置不能撥號", Toast.LENGTH_SHORT).show() }
    }
}
