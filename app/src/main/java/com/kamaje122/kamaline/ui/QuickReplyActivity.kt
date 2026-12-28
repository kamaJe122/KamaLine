package com.kamaje122.kamaline.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kamaje122.kamaline.cache.CachedChat
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.core.FreeSlots
import com.kamaje122.kamaline.core.Replier
import com.kamaje122.kamaline.core.Speaker
import com.kamaje122.kamaline.core.Templates
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.data.Status
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.maps.GoogleMaps
import com.kamaje122.kamaline.ui.common.Avatar
import com.kamaje122.kamaline.ui.common.KmButton
import com.kamaje122.kamaline.ui.common.LockGate
import com.kamaje122.kamaline.ui.common.Tone
import com.kamaje122.kamaline.ui.common.gap
import com.kamaje122.kamaline.ui.theme.KamaLineTheme
import com.kamaje122.kamaline.ui.theme.LocalKm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** 快速回覆小視窗。外部連結只能預填文字，一定要使用者自己按送出。 */
class QuickReplyActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val key = intent.getStringExtra(EXTRA_KEY).orEmpty()
        val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()
        setContent {
            KamaLineTheme {
                Surface { LockGate { ReplyPanel(key, text, onClose = { finish() }) } }
            }
        }
    }

    companion object {
        private const val EXTRA_KEY = "key"
        private const val EXTRA_TEXT = "text"
        fun intent(context: Context, key: String, text: String = "") =
            Intent(context, QuickReplyActivity::class.java).putExtra(EXTRA_KEY, key).putExtra(EXTRA_TEXT, text).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

/** 語音輸入。 */
@Composable
fun rememberVoiceInput(onText: (String) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode == Activity.RESULT_OK) r.data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.let(onText)
    }
    return {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-TW").putExtra(RecognizerIntent.EXTRA_PROMPT, "請說出要回覆的內容")
        runCatching { launcher.launch(i) }.onFailure { Toast.makeText(ctx.applicationContext, "這支手機沒有語音輸入，請改用鍵盤上的麥克風", Toast.LENGTH_LONG).show() }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ReplyPanel(firstKey: String, prefill: String, onClose: () -> Unit) {
    val ctx = LocalContext.current; val app = ctx.km; val s = LocalKm.current; val scope = rememberCoroutineScope()
    var key by rememberSaveable { mutableStateOf(firstKey) }
    var text by rememberSaveable { mutableStateOf(prefill) }
    var chat by remember { mutableStateOf<ChatEntity?>(null) }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var filling by rememberSaveable { mutableStateOf<String?>(null) }
    var confirm by remember { mutableStateOf<String?>(null) }
    var chosen by remember(key) { mutableStateOf<CachedChat?>(null) }
    LaunchedEffect(key) { chat = app.repository.get(key) }
    val name = chat?.let { app.nameOf(it, s) } ?: "…"

    fun append(t: String) { text = if (text.isBlank()) t else "$text$t"; error = null }
    suspend fun next(): Boolean {
        if (!s.nextAfterReply) return false
        val n = app.repository.all().filter { it.key != key && !it.archived && (it.unread > 0 || it.status == Status.REPLY) && ChatIntentCache.get(it.key)?.replyIntent != null }
            .maxByOrNull { it.lastSeenAt } ?: return false
        key = n.key; text = ""; return true
    }
    fun send(t: String) {
        val r = Replier.send(ctx, chat, key, t.trim(), chosen)
        if (r != null) { error = r; return }
        Toast.makeText(ctx.applicationContext, "已傳給 $name", Toast.LENGTH_SHORT).show()
        scope.launch { if (!next()) onClose() }
    }
    fun ask(t: String) { if (s.confirmSend) confirm = t else send(t) }
    val voice = rememberVoiceInput { append(it) }
    val calendar = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (!ok) error = "沒有行事曆權限，無法找空檔"
        else scope.launch {
            val slots = withContext(Dispatchers.IO) { runCatching { FreeSlots.fromCalendar(ctx) }.getOrDefault(emptyList()) }
            if (slots.isEmpty()) error = "這七天沒有找到一小時的空檔" else append("我這幾天有空：${FreeSlots.text(slots)}")
        }
    }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(gap() + 2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            chat?.let { Avatar(it, 48.dp) }
            Column(Modifier.weight(1f)) {
                Text("回覆給", style = MaterialTheme.typography.labelMedium)
                Text(name, style = MaterialTheme.typography.titleLarge)
            }
        }
        chat?.let { c ->
            if (c.note.isNotBlank()) Text("📝 ${c.note}", style = MaterialTheme.typography.bodySmall, maxLines = 2)
            c.lastPreview?.takeIf { !s.hidePreview }?.let { p ->
                Text("最後訊息：$p", style = MaterialTheme.typography.bodyMedium, maxLines = 4)
                Row(horizontalArrangement = Arrangement.spacedBy(gap())) {
                    KmButton("念給我聽", { Speaker.say(ctx, "$name 說，$p") }, icon = "🔊", tone = Tone.OUTLINE)
                    KmButton("翻譯", { translate(ctx, p) }, icon = "🌐", tone = Tone.OUTLINE)
                }
            }
            val options = ChatIntentCache.candidates(key)
            if (c.needsChoice && s.sameNameWarn && options.size > 1) {
                Text("⚠️ 有 ${options.size} 個人都叫這個名字，請先選：", color = MaterialTheme.colorScheme.error)
                options.forEach { o ->
                    Card(Modifier.fillMaxWidth().clickable { chosen = o }) { Text((if (chosen === o) "✅ " else "◻️ ") + (o.preview ?: "沒有存訊息"), Modifier.padding(12.dp)) }
                }
            }
        }
        OutlinedTextField(
            value = text, onValueChange = { text = it; error = null }, modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("輸入要回覆的內容") },
            supportingText = { when { error != null -> Text(error!!, color = MaterialTheme.colorScheme.error); text.isBlank() -> Text("可以打字、用說的，或點下面的範本") } },
            minLines = 2, maxLines = 6,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap())) {
            KmButton("取消", onClose, Modifier.weight(1f), tone = Tone.OUTLINE)
            KmButton("送出", { ask(text) }, Modifier.weight(1f), tone = Tone.FILLED, enabled = text.isNotBlank())
        }
        Row(horizontalArrangement = Arrangement.spacedBy(gap())) {
            KmButton("用說的", voice, icon = "🎤", help = "按一下開始說話，說完會變成文字")
            KmButton("插入空檔", { calendar.launch(Manifest.permission.READ_CALENDAR) }, icon = "📅", help = "從手機行事曆找出這七天有空的時段")
        }
        val emojis = s.emojis.split(' ').filter { it.isNotBlank() }
        if (emojis.isNotEmpty()) FlowRow { emojis.forEach { e -> TextButton(onClick = { append(e) }) { Text(e, style = MaterialTheme.typography.titleLarge) } } }
        val list = Templates.forMonth(s.templates, LocalDate.now().monthValue)
        if (list.isNotEmpty()) Text("範本：點文字放進輸入框，點 ➤ 直接送出", style = MaterialTheme.typography.labelMedium)
        list.forEach { t ->
            val hasBlank = Templates.blanks(t).isNotEmpty()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap())) {
                KmButton(Templates.fill(t, name).ifBlank { t }, { if (hasBlank) filling = t else append(Templates.fill(t, name)) }, Modifier.weight(1f), tone = Tone.OUTLINE, help = "把這句放進輸入框")
                KmButton(if (hasBlank) "填寫" else "➤", { if (hasBlank) filling = t else ask(Templates.fill(t, name)) }, help = if (hasBlank) "填好空格再送出" else "直接送出：" + Templates.fill(t, name))
            }
        }
    }

    filling?.let { t -> BlankDialog(t, name, onDismiss = { filling = null }, address = if (s.hidePreview || s.anonymous) "" else GoogleMaps.addressIn(chat?.lastPreview)) { filled -> filling = null; text = ""; append(filled) } }
    confirm?.let { t ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("即將傳給：$name") }, text = { Text(t) },
            confirmButton = { TextButton(onClick = { confirm = null; send(t) }) { Text("確定送出") } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("再看一下") } },
        )
    }
}

/** 填寫範本裡的 [空格]。[分鐘] 可以用 Google 地圖查；[address] 是對方說的地址。 */
@Composable
fun BlankDialog(template: String, name: String, onDismiss: () -> Unit, address: String = "", onDone: (String) -> Unit) {
    val blanks = remember(template) { Templates.blanks(template) }
    val values = remember(template) { mutableStateMapOf<String, String>().apply { blanks.forEach { put(it.label, it.default) } } }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("填一下空格") },
        text = { BlankFields(template, name, address, values) },
        confirmButton = { TextButton(enabled = blanks.all { values[it.label]?.isNotBlank() == true }, onClick = { onDone(Templates.fill(template, name, values = values)) }) { Text("放進輸入框") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 視窗裡的內容；分開寫才能單獨測。 */
@Composable
fun BlankFields(template: String, name: String, address: String, values: MutableMap<String, String>) =
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Templates.blanks(template).forEach { b ->
            OutlinedTextField(values[b.label].orEmpty(), { values[b.label] = it }, label = { Text(b.label) }, singleLine = true)
            if (b.label.endsWith("分鐘")) WayFinder(address) { values[b.label] = it.toString() }
        }
        Text("預覽：" + Templates.fill(template, name, values = values), style = MaterialTheme.typography.bodySmall)
    }

/** 交給手機裡的翻譯 App；KamaLine 自己不會把訊息傳出去。 */
fun translate(c: Context, text: String) {
    val tries = listOf(
        Intent(Intent.ACTION_TRANSLATE).putExtra(Intent.EXTRA_TEXT, text),
        Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain").putExtra(Intent.EXTRA_PROCESS_TEXT, text).putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true).setPackage("com.google.android.apps.translate"),
    )
    if (tries.none { i -> runCatching { c.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess })
        Toast.makeText(c.applicationContext, "請先安裝 Google 翻譯 App", Toast.LENGTH_LONG).show()
}
