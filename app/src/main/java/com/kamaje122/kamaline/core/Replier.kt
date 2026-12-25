package com.kamaje122.kamaline.core

import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import com.kamaje122.kamaline.cache.CachedChat
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.km
import kotlinx.coroutines.launch

/** 透過 LINE 通知的回覆欄位（RemoteInput）送出文字。所有送出都走這裡。 */
object Replier {

    /** @return 錯誤訊息；null 表示已交給 LINE */
    fun send(context: Context, chat: ChatEntity?, key: String, text: String, chosen: CachedChat? = null): String? {
        if (text.isBlank()) return "請先輸入內容"
        if (chosen == null && chat?.needsChoice == true && ChatIntentCache.candidates(key).size > 1)
            return "有兩位以上同名的人，請先選是哪一位"
        val entry = chosen ?: ChatIntentCache.get(key)
        val pi = entry?.replyIntent ?: return "這個聊天室現在不能快速回覆，請等對方再傳一次訊息"
        return try {
            val inputs = entry.replyInputs.toTypedArray()
            val intent = Intent()
            val results = Bundle().apply { inputs.forEach { putCharSequence(it.resultKey, text) } }
            RemoteInput.addResultsToIntent(inputs, intent, results)
            pi.send(context, 0, intent)
            context.km.appScope.launch { context.km.repository.markReplied(key) }
            Notifier.cancel(context, key)
            null
        } catch (e: android.app.PendingIntent.CanceledException) {
            "回覆入口已經過期，請等對方再傳一次訊息"
        } catch (e: Exception) {
            "送出失敗，請改用 LINE 回覆（${e.javaClass.simpleName}）"
        }
    }
}
