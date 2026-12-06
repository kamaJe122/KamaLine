package com.kamaje122.kamaline.ui

import android.app.Activity
import android.app.ActivityOptions
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.widget.Toast
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.parser.LineNotificationParser
import kotlinx.coroutines.launch

/** 送出聊天室入口；失敗時打開 LINE 首頁並提示。 */
object ChatLauncher {

    /** @return true 代表成功進入聊天室 */
    fun open(activity: Activity, key: String): Boolean {
        val pending = ChatIntentCache.get(key)?.contentIntent
        if (pending != null) {
            try {
                val opts = ActivityOptions.makeBasic().apply {
                    if (Build.VERSION.SDK_INT >= 34) {
                        // Android 14+ 必須明確允許，否則會被背景啟動限制擋掉
                        @Suppress("DEPRECATION")
                        pendingIntentBackgroundActivityStartMode =
                            ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                    }
                }
                pending.send(activity, 0, null, null, null, null, opts.toBundle())
                return true
            } catch (e: PendingIntent.CanceledException) {
                ChatIntentCache.remove(key)
            }
        }
        fallback(activity, key)
        return false
    }

    private fun fallback(activity: Activity, key: String) {
        val app = activity.km
        activity.packageManager.getLaunchIntentForPackage(LineNotificationParser.LINE_PACKAGE)
            ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ?.let { runCatching { activity.startActivity(it) } }
            ?: Toast.makeText(app, "找不到 LINE，請確認已安裝", Toast.LENGTH_LONG).show()

        app.appScope.launch {
            val chat = app.repository.get(key)
            val name = chat?.shownName ?: "這位聯絡人"
            if (chat != null) app.repository.markBroken(key)
            activity.runOnUiThread {
                Toast.makeText(app, "$name 的聊天室入口已失效，請等對方再傳一次訊息", Toast.LENGTH_LONG).show()
            }
        }
    }
}
