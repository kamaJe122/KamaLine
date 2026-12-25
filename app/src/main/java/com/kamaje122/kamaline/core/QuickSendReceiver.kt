package com.kamaje122.kamaline.core

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.kamaje122.kamaline.km
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/** 從通知、手錶、小工具一點就送。只有 KamaLine 自己能呼叫（不對外開放）。 */
class QuickSendReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val key = intent.getStringExtra("key") ?: return
        val template = intent.getStringExtra("text") ?: return
        sendAsync(context, key, template, goAsync())
    }

    companion object {
        fun pending(c: Context, key: String, template: String): PendingIntent = PendingIntent.getBroadcast(
            c, (key + template).hashCode(),
            Intent(c, QuickSendReceiver::class.java).setData(Uri.parse("km://send/$key/${template.hashCode()}")).putExtra("key", key).putExtra("text", template),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        internal fun sendAsync(context: Context, key: String, template: String, done: PendingResult? = null) {
            val app = context.km
            app.appScope.launch {
                try {
                    val chat = app.repository.get(key)
                    val text = Templates.fill(template, chat?.shownName.orEmpty())
                    val error = Replier.send(app, chat, key, text)
                    withContext(Dispatchers.Main) {
                        Toast.makeText(app, error ?: "已傳給 ${chat?.let { app.nameOf(it) } ?: "對方"}：$text", Toast.LENGTH_LONG).show()
                    }
                } finally { done?.finish() }
            }
        }
    }
}

/**
 * 給 Tasker 這類自動化工具用。預設關閉；開啟後要帶對的密語才會動作。
 * 動作：com.kamaje122.kamaline.REPLY，附帶 token、c（聊天室代號）、text。
 */
class AutomationReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val s = context.km.settings.current
        val token = intent.getStringExtra("token").orEmpty()
        if (!s.automation || s.automationToken.length < 8) return
        if (!MessageDigest.isEqual(token.toByteArray(), s.automationToken.toByteArray())) return
        val code = intent.getStringExtra("c") ?: return
        val text = intent.getStringExtra("text") ?: return
        QuickSendReceiver.sendAsync(context, context.km.repository.resolve(code), text, goAsync())
    }

    companion object { const val ACTION = "com.kamaje122.kamaline.REPLY" }
}
