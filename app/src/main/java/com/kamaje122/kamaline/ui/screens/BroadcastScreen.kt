package com.kamaje122.kamaline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.core.Replier
import com.kamaje122.kamaline.core.Templates
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.ui.BlankDialog
import com.kamaje122.kamaline.ui.MainViewModel
import com.kamaje122.kamaline.ui.common.KmButton
import com.kamaje122.kamaline.ui.common.Tone
import com.kamaje122.kamaline.ui.common.gap
import com.kamaje122.kamaline.ui.rememberVoiceInput
import com.kamaje122.kamaline.ui.theme.LocalKm
import java.time.LocalDate

/** 同一句話一次送給多個聊天室。{稱呼} 會換成各自的名稱。 */
@Composable
fun BroadcastScreen(vm: MainViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current; val s = LocalKm.current
    val selected by vm.selected.collectAsStateWithLifecycle()
    val all by vm.chats.collectAsStateWithLifecycle()
    val keys by ChatIntentCache.availableKeys.collectAsStateWithLifecycle()
    val chats = all.filter { it.key in selected }
    var text by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf(false) }
    var filling by remember { mutableStateOf<String?>(null) }
    val results = remember { mutableStateMapOf<String, String>() }
    val voice = rememberVoiceInput { text += it }
    fun canReply(k: String) = k in keys && ChatIntentCache.get(k)?.replyIntent != null
    // 同名的分不出是哪一位，不能一次傳送，要個別回覆
    fun unsure(c: com.kamaje122.kamaline.data.ChatEntity) = c.needsChoice && ChatIntentCache.candidates(c.key).size > 1
    val ready = chats.filter { canReply(it.key) && !unsure(it) && results[it.key] != OK }

    Page("一次傳送", onBack) {
        Block("要傳什麼") {
            OutlinedTextField(text, { text = it }, Modifier.fillMaxWidth(), minLines = 3, placeholder = { Text("每個人都會收到同樣的內容") }, supportingText = { Text("打 {稱呼} 會自動換成每個人的名稱") })
            Row(horizontalArrangement = Arrangement.spacedBy(gap())) { KmButton("用說的", voice, icon = "🎤"); KmButton("{稱呼}", { text += "{稱呼}" }, tone = Tone.OUTLINE) }
            Templates.forMonth(s.templates, LocalDate.now().monthValue).forEach { t ->
                KmButton(t, { if (Templates.blanks(t).isEmpty()) text = t else filling = t }, Modifier.fillMaxWidth(), tone = Tone.OUTLINE)
            }
        }
        Block("傳給 ${chats.size} 個聊天室") {
            chats.forEach { c ->
                val r = results[c.key]
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(ctx.km.nameOf(c, s), Modifier.weight(1f))
                    Text(when { r == OK -> "✅ 已送出"; r != null -> "⚠️ $r"; unsure(c) -> "🟡 同名，請個別回覆"; canReply(c.key) -> "🟢"; else -> "🔴 要等對方傳訊息" }, color = if (r != null && r != OK) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        KmButton(if (ready.isEmpty()) "沒有可以送的聊天室" else "送給 ${ready.size} 個聊天室", { confirm = true }, Modifier.fillMaxWidth(), tone = Tone.FILLED, enabled = text.isNotBlank() && ready.isNotEmpty())
        if (results.isNotEmpty()) KmButton("完成", { vm.selected.value = emptySet(); onBack() }, Modifier.fillMaxWidth())
    }
    if (confirm) ConfirmDialog("送給這 ${ready.size} 個聊天室？", ready.joinToString("、") { ctx.km.nameOf(it, s) } + "\n\n「$text」", "全部送出", { confirm = false }) {
        confirm = false
        ready.forEach { c -> results[c.key] = Replier.send(ctx, c, c.key, Templates.fill(text, c.shownName)) ?: OK }
    }
    filling?.let { t -> BlankDialog(t, "{稱呼}", { filling = null }) { text = it; filling = null } }
}

private const val OK = "ok"
