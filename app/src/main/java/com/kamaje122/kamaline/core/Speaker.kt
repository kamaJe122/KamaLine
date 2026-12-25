package com.kamaje122.kamaline.core

import android.content.Context
import android.speech.tts.TextToSpeech
import android.widget.Toast
import java.util.Locale

/** 文字轉語音（TTS）：念名字、念最新訊息、念按鈕說明。 */
object Speaker {
    private var tts: TextToSpeech? = null
    private var ready = false
    private var pending: String? = null

    fun say(context: Context, text: String) {
        if (text.isBlank()) return
        val app = context.applicationContext
        val engine = tts
        if (engine != null && ready) { engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "km"); return }
        pending = text
        if (engine != null) return
        tts = TextToSpeech(app) { status ->
            val e = tts
            if (status != TextToSpeech.SUCCESS || e == null) {
                tts = null; Toast.makeText(app, "這支手機沒有可用的語音，請到系統設定安裝文字轉語音", Toast.LENGTH_LONG).show()
                return@TextToSpeech
            }
            if (e.setLanguage(Locale.TAIWAN) < TextToSpeech.LANG_AVAILABLE) e.setLanguage(Locale.getDefault())
            ready = true
            pending?.let { e.speak(it, TextToSpeech.QUEUE_FLUSH, null, "km") }; pending = null
        }
    }

    fun stop() { tts?.stop() }
}
