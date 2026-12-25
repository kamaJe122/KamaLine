package com.kamaje122.kamaline.ui.screens

import android.app.Activity
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.data.ChatOrganizer
import com.kamaje122.kamaline.data.ChatRow
import com.kamaje122.kamaline.data.Status
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.parser.MessageFilter
import com.kamaje122.kamaline.ui.MainViewModel
import com.kamaje122.kamaline.ui.QuickReplyActivity
import com.kamaje122.kamaline.ui.common.Avatar
import com.kamaje122.kamaline.ui.common.Clip
import com.kamaje122.kamaline.ui.common.KmButton
import com.kamaje122.kamaline.ui.common.Tone
import com.kamaje122.kamaline.ui.common.agoText
import com.kamaje122.kamaline.ui.common.gap
import com.kamaje122.kamaline.ui.common.qrBitmap
import com.kamaje122.kamaline.ui.common.timeText
import com.kamaje122.kamaline.ui.theme.LocalKm
import com.kamaje122.kamaline.util.LinkBuilder
import com.kamaje122.kamaline.util.LinkFormats

/** 一個聊天室的所有動作，分成四區。 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ChatSheet(vm: MainViewModel, r: ChatRow, go: (String) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current; val s = LocalKm.current; val c = r.chat; val name = ctx.km.nameOf(c, s)
    var qr by remember { mutableStateOf(false) }; var merge by remember { mutableStateOf(false) }; var info by remember { mutableStateOf(false) }
    var copy by remember { mutableStateOf(false) }; var folder by remember { mutableStateOf(false) }; var prefill by remember { mutableStateOf(false) }
    ModalBottomSheet(onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.verticalScroll(rememberScrollState()).navigationBarsPadding().padding(20.dp, 0.dp, 20.dp, 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Avatar(c, 56.dp); Text(name, style = MaterialTheme.typography.titleLarge)
            }
            Group("常用") {
                KmButton("打開聊天室", { onClose(); openChat(ctx as Activity, c.key) }, icon = "💬", tone = Tone.FILLED)
                KmButton("快速回覆", { onClose(); ctx.startActivity(QuickReplyActivity.intent(ctx, c.key)) }, icon = "↩️")
                KmButton("編輯資料", { onClose(); go("edit/${c.key}") }, icon = "✏️", help = "改名稱、備註、標籤、預約日期、電話、鈴聲")
                if (c.unread > 0) KmButton("標成已看過", { vm.edit(c.key) { it.copy(unread = 0, urgent = false) }; onClose() }, icon = "👀")
            }
            Text("狀態", style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(gap())) {
                Status.labels.forEachIndexed { i, l -> FilterChip(c.status == i, { vm.edit(c.key) { it.copy(status = i) } }, { Text(l) }) }
            }
            Group("連結") {
                KmButton("複製連結", { Clip.copy(ctx, LinkBuilder.webLink(c.linkId), "已複製 $name 的連結"); onClose() }, icon = "🔗", help = "貼到 Notion、行事曆、備忘錄都可以")
                KmButton("複製回覆連結", { Clip.copy(ctx, LinkBuilder.webReplyLink(c.linkId), "已複製回覆連結"); onClose() }, icon = "↩️", help = "點這個連結會直接跳出回覆框")
                KmButton("回覆連結加預填文字", { prefill = true }, icon = "📝", help = "例如先填好訂單編號")
                KmButton("Notion／試算表格式", { copy = true }, icon = "📋")
                KmButton("QR Code", { qr = true }, icon = "▦", help = "給手機掃，或印出來貼在教案上")
                KmButton("加進行事曆", {
                    val i = Intent(Intent.ACTION_INSERT, CalendarContract.Events.CONTENT_URI).putExtra(CalendarContract.Events.TITLE, name)
                        .putExtra(CalendarContract.Events.DESCRIPTION, "打開聊天室：${LinkBuilder.webLink(c.linkId)}")
                    if (c.dueAt > 0) i.putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, c.dueAt).putExtra(CalendarContract.EXTRA_EVENT_END_TIME, c.dueAt + 3_600_000)
                    runCatching { ctx.startActivity(i) }.onFailure { Toast.makeText(ctx.applicationContext, "找不到行事曆 App", Toast.LENGTH_SHORT).show() }
                }, icon = "📅", help = "行程裡會附上聊天室連結")
                KmButton("分享", { Clip.share(ctx, "$name　${LinkBuilder.webLink(c.linkId)}") }, icon = "📤")
            }
            Group("整理") {
                KmButton(if (c.pinned) "取消釘選" else "釘選", { vm.edit(c.key) { it.copy(pinned = !it.pinned) }; onClose() }, icon = "📌")
                KmButton(if (c.folder.isEmpty()) "放進分組" else "換分組", { folder = true }, icon = "📁")
                KmButton("放到桌面", {
                    if (!ctx.km.surfaces.canPin() || !ctx.km.surfaces.pin(c)) Toast.makeText(ctx.applicationContext, "這個桌面不支援直接加入，請改用小工具", Toast.LENGTH_LONG).show()
                }, icon = "📱")
                KmButton("設成快速設定磚", { vm.set { it.copy(tileKey = c.key) }; Toast.makeText(ctx.applicationContext, "已設定。下拉通知欄，編輯磚塊，加入「KM 直達」", Toast.LENGTH_LONG).show() }, icon = "⬇️")
                KmButton(if (c.archived) "放回清單" else "收起來", { vm.edit(c.key) { it.copy(archived = !it.archived) }; onClose() }, icon = "🗄", help = "完工、結案、停課或不認識的群，先收起來不刪除")
                KmButton("合併到另一個", { merge = true }, icon = "🔀", help = "對方改了暱稱變成兩列時，合併成一列")
                KmButton("詳細資料", { info = true }, icon = "🔎", tone = Tone.OUTLINE)
                KmButton("刪除", { onClose(); vm.delete(listOf(c.key)) }, icon = "🗑", tone = Tone.DANGER)
            }
        }
    }
    if (qr) QrDialog(name, LinkBuilder.webLink(c.linkId)) { qr = false }
    if (copy) CopyDialog(listOf(c), { copy = false }) { copy = false; onClose() }
    if (folder) FolderDialog(vm, c.folder, { folder = false }) { f -> vm.edit(c.key) { it.copy(folder = f) }; folder = false; onClose() }
    if (merge) MergeDialog(vm, c, { merge = false }) { merge = false; onClose() }
    if (info) DetailDialog(r) { info = false }
    if (prefill) TextDialog("預填的文字", "", "例如：訂單編號 12345", { prefill = false }) { t -> Clip.copy(ctx, LinkBuilder.webReplyLink(c.linkId, t), "已複製，點連結時會先填好這段字"); prefill = false; onClose() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Group(title: String, content: @Composable () -> Unit) {
    Text(title, style = MaterialTheme.typography.labelLarge)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(gap()), verticalArrangement = Arrangement.spacedBy(gap())) { content() }
}

@Composable
fun ConfirmDialog(title: String, body: String, ok: String, onDismiss: () -> Unit, onOk: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss, title = { Text(title) }, text = { Text(body) },
    confirmButton = { TextButton(onClick = onOk) { Text(ok) } }, dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
)

@Composable
fun TextDialog(title: String, initial: String, hint: String, onDismiss: () -> Unit, allowEmpty: Boolean = false, note: String = "", onOk: (String) -> Unit) {
    var t by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text(title) },
        text = { OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth(), placeholder = { Text(hint) }, supportingText = if (note.isEmpty()) null else ({ Text(note) })) },
        confirmButton = { TextButton(enabled = allowEmpty || t.isNotBlank(), onClick = { onOk(t.trim()) }) { Text("確定") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@Composable
fun CopyDialog(chats: List<ChatEntity>, onClose: () -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current; val s = LocalKm.current
    AlertDialog(
        onDismissRequest = onClose, title = { Text(if (chats.size == 1) "要複製成哪種格式？" else "複製 ${chats.size} 個聊天室的連結") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LinkFormats.Kind.entries.forEach { k ->
                    KmButton("${k.label}\n${k.hint}", {
                        val name: (ChatEntity) -> String = { ctx.km.nameOf(it, s) }
                        Clip.copy(ctx, LinkFormats.text(k, chats, name), "已複製，直接貼上就可以", LinkFormats.html(k, chats, name)); onDone()
                    }, Modifier.fillMaxWidth(), tone = Tone.OUTLINE)
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("關閉") } },
    )
}

@Composable
fun FolderDialog(vm: MainViewModel, current: String, onClose: () -> Unit, onPick: (String) -> Unit) {
    val names by vm.folderNames.collectAsStateWithLifecycle()
    var new by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onClose, title = { Text("放進哪個分組？") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                names.forEach { n -> KmButton("📁 $n", { onPick(n) }, Modifier.fillMaxWidth(), tone = if (n == current) Tone.FILLED else Tone.OUTLINE) }
                if (current.isNotEmpty()) KmButton("不分組", { onPick("") }, Modifier.fillMaxWidth(), tone = Tone.OUTLINE)
                OutlinedTextField(new, { new = it.take(20) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("新的分組名稱") })
            }
        },
        confirmButton = {
            TextButton(enabled = new.isNotBlank(), onClick = {
                val n = new.trim()
                vm.set { s -> if (s.folder(n) != null) s else s.copy(folders = s.folders + com.kamaje122.kamaline.data.FolderRule(n, com.kamaje122.kamaline.core.Avatars.PALETTE[s.folders.size % 8])) }
                onPick(n)
            }) { Text("建立並放入") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("取消") } },
    )
}

@Composable
fun QrDialog(name: String, link: String, onClose: () -> Unit) {
    val img = remember(link) { qrBitmap(link).asImageBitmap() }
    AlertDialog(
        onDismissRequest = onClose, title = { Text(name, Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Image(img, "QR Code", Modifier.size(240.dp)); Text("用有裝 KamaLine 的這支手機掃描，就會打開聊天室。", textAlign = TextAlign.Center)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("關閉") } },
    )
}

@Composable
private fun MergeDialog(vm: MainViewModel, from: ChatEntity, onClose: () -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current; val s = LocalKm.current
    val chats by vm.chats.collectAsStateWithLifecycle()
    var q by remember { mutableStateOf("") }; var target by remember { mutableStateOf<ChatEntity?>(null) }
    val list = chats.filter { it.key != from.key && it.isGroup == from.isGroup && (q.isBlank() || ChatOrganizer.matches(it, MessageFilter.fold(q))) }
    AlertDialog(
        onDismissRequest = onClose, title = { Text("「${ctx.km.nameOf(from, s)}」和誰是同一個？") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("搜尋") })
                LazyColumn(Modifier.heightIn(max = 300.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(list, key = { it.key }) { c -> KmButton(ctx.km.nameOf(c, s), { target = c }, Modifier.fillMaxWidth(), tone = Tone.OUTLINE) }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("取消") } },
    )
    target?.let { t ->
        ConfirmDialog("合併成「${ctx.km.nameOf(t, s)}」？", "兩列會變成一列，備註和標籤都保留，舊的連結也會打開這一位。合併後不能拆開，請確認真的是同一個。", "合併", { target = null }) { vm.merge(from.key, t.key); onDone() }
    }
}

/** 除錯用：代號怎麼來的、入口什麼時候更新。 */
@Composable
private fun DetailDialog(r: ChatRow, onClose: () -> Unit) {
    val ctx = LocalContext.current; val c = r.chat; val e = ChatIntentCache.get(c.key)
    val text = buildString {
        appendLine("代號：${c.key}")
        appendLine("連結代號：${c.linkId}")
        appendLine("代號來源：" + when (c.keySource) { "SHORTCUT_ID" -> "LINE 識別碼（最準）"; "CONVERSATION_TITLE" -> "群組名稱"; else -> "對方名稱（可能同名）" })
        appendLine("入口：" + if (r.available) "可用" else "沒有")
        appendLine("入口更新：" + if (c.entryAt > 0) "${timeText(c.entryAt)}（${agoText(c.entryAt)}）" else "還沒有")
        appendLine("快速回覆：" + if (e?.replyIntent != null) "可用" else "沒有")
        appendLine("可能的對象：${ChatIntentCache.candidates(c.key).size} 個")
        append("最後訊息：${timeText(c.lastSeenAt)}")
    }
    AlertDialog(
        onDismissRequest = onClose, title = { Text("詳細資料") }, text = { Text(text, fontFamily = FontFamily.Default) },
        confirmButton = { TextButton(onClick = onClose) { Text("關閉") } }, dismissButton = { TextButton(onClick = { Clip.copy(ctx, text, "已複製") }) { Text("複製") } },
    )
}
