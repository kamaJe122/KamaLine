package com.kamaje122.kamaline.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.kamaje122.kamaline.core.Avatars
import com.kamaje122.kamaline.data.Alert
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.data.Expire
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.ui.MainViewModel
import com.kamaje122.kamaline.ui.common.KmButton
import com.kamaje122.kamaline.ui.common.Tone
import com.kamaje122.kamaline.ui.common.dueText
import com.kamaje122.kamaline.ui.common.gap
import kotlinx.coroutines.launch

/** 編輯一個聊天室的所有資料。 */
@Composable
fun EditScreen(vm: MainViewModel, key: String, onBack: () -> Unit) {
    val ctx = LocalContext.current
    var chat by remember { mutableStateOf<ChatEntity?>(null) }
    LaunchedEffect(key) { chat = ctx.km.repository.get(key) ?: return@LaunchedEffect onBack() }
    Page("編輯聊天室", onBack) { chat?.let { Form(vm, it, onBack) } ?: CircularProgressIndicator() }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Form(vm: MainViewModel, c: ChatEntity, onBack: () -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    var name by rememberSaveable { mutableStateOf(c.customName.orEmpty()) }
    var code by rememberSaveable { mutableStateOf(c.codeName) }
    var note by rememberSaveable { mutableStateOf(c.note) }
    var tags by rememberSaveable { mutableStateOf(c.tags) }
    var phone by rememberSaveable { mutableStateOf(c.phone) }
    var slug by rememberSaveable { mutableStateOf(c.slug) }
    var folder by rememberSaveable { mutableStateOf(c.folder) }
    var color by rememberSaveable { mutableIntStateOf(c.color) }
    var due by rememberSaveable { mutableLongStateOf(c.dueAt) }
    var expire by rememberSaveable { mutableIntStateOf(c.expire) }
    var birthday by rememberSaveable { mutableStateOf(c.birthday) }
    var alert by rememberSaveable { mutableIntStateOf(c.alert) }
    var noPreview by rememberSaveable { mutableStateOf(c.noPreview) }
    var confirmOpen by rememberSaveable { mutableStateOf(c.confirmOpen) }
    var same by rememberSaveable { mutableStateOf(c.samePerson) }
    var pick by remember { mutableStateOf(false) }

    fun save() {
        scope.launch {
            val err = ctx.km.repository.setSlug(c.key, slug)
            if (err != null) { Toast.makeText(ctx.applicationContext, err, Toast.LENGTH_LONG).show(); return@launch }
            ctx.km.repository.edit(c.key) {
                it.copy(
                    customName = name.trim().ifEmpty { null }, codeName = code.trim(), note = note.trim(), tags = tags.trim(), phone = phone.trim(), folder = folder,
                    color = color, dueAt = due, expire = expire, birthday = birthday, alert = alert, noPreview = noPreview, confirmOpen = confirmOpen,
                    samePerson = same, lastPreview = if (noPreview) null else it.lastPreview,
                )
            }
            if (noPreview) Avatars.delete(ctx, c.key)
            ctx.km.surfaces.refresh(); onBack()
        }
    }

    Block("認出是誰") {
        OutlinedTextField(name, { name = it }, Modifier.fillMaxWidth(), label = { Text("我取的名稱") }, placeholder = { Text(c.displayName) }, supportingText = { Text("LINE 上的名稱：${c.displayName}") }, singleLine = true)
        OutlinedTextField(note, { note = it }, Modifier.fillMaxWidth(), label = { Text("備註") }, placeholder = { Text("地址、保單、染膏色號、過敏、統編…") }, minLines = 2)
        OutlinedTextField(tags, { tags = it }, Modifier.fillMaxWidth(), label = { Text("標籤") }, placeholder = { Text("買方，內湖，三房") }, supportingText = { Text("用逗號分開，可以搜尋") }, singleLine = true)
        OutlinedTextField(phone, { phone = it }, Modifier.fillMaxWidth(), label = { Text("電話") }, supportingText = { Text("入口失效時，可以改用打的") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        OutlinedTextField(code, { code = it }, Modifier.fillMaxWidth(), label = { Text("代號") }, placeholder = { Text("案號或個案編號") }, supportingText = { Text("開啟匿名模式時，只會顯示這個") }, singleLine = true)
    }
    Block("分組與顏色") {
        ValueRow("分組", folder.ifEmpty { "不分組" }) { pick = true }
        Text("顏色標記")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(gap()), verticalArrangement = Arrangement.spacedBy(gap())) { Swatches(color) { color = it } }
    }
    Block("時間") {
        ValueRow("預約／出團／到期", dueText(due).ifEmpty { "沒有" }) { pickDate(ctx, due) { d -> pickTime(ctx, d.hour * 60 + d.minute) { m -> due = d.toLocalDate().atStartOfDay().plusMinutes(m.toLong()).ms() } } }
        if (due > 0) TextButton(onClick = { due = 0 }) { Text("清除日期") }
        ChoiceRow("過期後", Expire.labels.mapIndexed { i, l -> i to l }, expire, "沒填日期時，從最後一則訊息隔天算起") { expire = it }
        ValueRow("生日", birthday.replace('-', '/').ifEmpty { "沒有" }, "當天會排到最上面") { pickDate(ctx, 0) { birthday = "%02d-%02d".format(it.monthValue, it.dayOfMonth) } }
        if (birthday.isNotEmpty()) TextButton(onClick = { birthday = "" }) { Text("清除生日") }
    }
    Block("提醒與保護") {
        ChoiceRow("新訊息提醒", Alert.labels.mapIndexed { i, l -> i to (if (i == 0) "照分組設定" else l) }, alert) { alert = it }
        SwitchRow("打開前先確認", "會先顯示名稱和備註", confirmOpen) { confirmOpen = it }
        SwitchRow("不存訊息內容", "只留下時間，也不存頭像", noPreview) { noPreview = it }
        if (c.ambiguous) SwitchRow("同名的都是同一個人", "關掉後，每次打開都會先問是哪一位", same) { same = it }
    }
    Block("連結") {
        OutlinedTextField(slug, { slug = it.lowercase() }, Modifier.fillMaxWidth(), label = { Text("自訂連結代號") }, placeholder = { Text(c.linkId) }, supportingText = { Text("例如 brand-a。舊連結仍然可以用") }, singleLine = true)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(gap())) {
        KmButton("取消", onBack, Modifier.weight(1f), tone = Tone.OUTLINE)
        KmButton("儲存", { save() }, Modifier.weight(1f), tone = Tone.FILLED)
    }
    if (pick) FolderDialog(vm, folder, { pick = false }) { folder = it; pick = false }
}

/** 顏色選擇；0 = 自動。 */
@Composable
fun Swatches(value: Int, onPick: (Int) -> Unit) {
    KmButton("自動", { onPick(0) }, tone = if (value == 0) Tone.FILLED else Tone.OUTLINE)
    Avatars.PALETTE.forEachIndexed { i, v ->
        Box(
            Modifier.size(48.dp).border(if (v == value) 4.dp else 0.dp, if (v == value) MaterialTheme.colorScheme.onSurface else Color.Transparent, CircleShape)
                .background(Color(v), CircleShape).clickable { onPick(v) }.semantics { contentDescription = Avatars.PALETTE_NAMES[i] },
        )
    }
}
