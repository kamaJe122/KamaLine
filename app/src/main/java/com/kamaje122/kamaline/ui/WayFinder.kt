package com.kamaje122.kamaline.ui

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kamaje122.kamaline.maps.GoogleMaps
import com.kamaje122.kamaline.maps.Here
import com.kamaje122.kamaline.maps.MapsMcp
import com.kamaje122.kamaline.maps.TravelMode
import com.kamaje122.kamaline.ui.common.KmButton
import com.kamaje122.kamaline.ui.common.Tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 「約 [分鐘:5] 分鐘到」的分鐘用 Google 地圖查。
 * @param address 對方最後一則訊息裡的地址，按下去才會填進來；空的 = 沒有
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WayFinder(address: String, onMinutes: (Int) -> Unit) {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val maps = remember { GoogleMaps(ctx) }
    var open by remember { mutableStateOf(false) }
    var ready by remember { mutableStateOf(maps.isReady) }
    var askKey by remember { mutableStateOf(false) }
    var from by remember { mutableStateOf(maps.from) }
    var to by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf(maps.mode) }
    var busy by remember { mutableStateOf(false) }
    var said by remember { mutableStateOf("") }
    var failed by remember { mutableStateOf(false) }

    if (!open) { KmButton("用 Google 地圖查車程", { open = true; if (!ready) askKey = true }, Modifier.fillMaxWidth(), icon = "🚗", tone = Tone.TONAL) }

    fun say(text: String, bad: Boolean = false) { said = text; failed = bad }
    fun look() {
        maps.from = from; maps.mode = mode
        busy = true; say("正在查車程…")
        scope.launch {
            val result = runCatching {
                val start = if (from.trim() == GoogleMaps.HERE) Here.find(ctx) ?: throw MapsMcp.Failure("抓不到現在的位置，請打開手機定位，或自己填出發地。") else from
                withContext(Dispatchers.IO) { maps.way(start, to, mode) }
            }
            busy = false
            result.onSuccess { onMinutes(it.minutes); say("${mode.text} ${it.minutes} 分鐘・${"%.1f".format(it.meters / 1000.0)} 公里（Google Maps）") }
                .onFailure { say((it as? MapsMcp.Failure)?.message ?: "查不到，請自己填分鐘。", bad = true) }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        if (Here.allowed(ctx)) look() else say("沒有定位權限，請自己填出發地。", bad = true)
    }

    if (open) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!ready) KmButton("先貼上免費的 Google 地圖金鑰", { askKey = true }, Modifier.fillMaxWidth(), icon = "🔑", tone = Tone.OUTLINE)
        OutlinedTextField(from, { from = it }, Modifier.fillMaxWidth(), label = { Text("從哪裡出發") }, singleLine = true)
        if (from.trim() != GoogleMaps.HERE) KmButton("從現在的位置出發", { from = GoogleMaps.HERE }, icon = "📍", tone = Tone.OUTLINE)
        OutlinedTextField(to, { to = it }, Modifier.fillMaxWidth(), label = { Text("要去哪裡（地址或店名）") }, singleLine = true)
        if (address.isNotEmpty() && to != address) KmButton("用對方說的地址", { to = address }, icon = "💬", tone = Tone.OUTLINE, help = address)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { TravelMode.entries.forEach { m -> FilterChip(m == mode, { mode = m }, { Text(m.text) }) } }
        KmButton(if (busy) "查詢中…" else "查車程", {
            if (from.trim() == GoogleMaps.HERE && !Here.allowed(ctx)) permission.launch(Here.PERMISSIONS.toTypedArray()) else look()
        }, Modifier.fillMaxWidth(), icon = "🔍", tone = Tone.FILLED, enabled = ready && !busy && from.isNotBlank() && to.isNotBlank())
        if (said.isNotEmpty()) Text(said, style = MaterialTheme.typography.bodySmall, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }
    if (askKey) MapsKeyDialog { askKey = false; ready = maps.isReady }
}

/** 貼上金鑰的視窗。 */
@Composable
fun MapsKeyDialog(onClose: () -> Unit) = AlertDialog(
    onDismissRequest = onClose, title = { Text("Google 地圖金鑰") }, text = { MapsKeyForm() },
    confirmButton = { TextButton(onClick = onClose) { Text("關閉") } },
)

/** 貼上金鑰，試過能不能用。 */
@Composable
fun MapsKeyForm() {
    val ctx = LocalContext.current; val scope = rememberCoroutineScope()
    val maps = remember { GoogleMaps(ctx) }
    var key by remember { mutableStateOf(maps.key) }
    var ready by remember { mutableStateOf(maps.isReady) }
    var said by remember { mutableStateOf(maps.usage) }
    var failed by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    fun save() {
        maps.key = key; ready = maps.isReady; failed = false
        if (!ready) { said = "已移除金鑰"; return }
        busy = true; said = "正在測試…"
        scope.launch {
            val problem = withContext(Dispatchers.IO) { runCatching { maps.tryKey() }.exceptionOrNull() }
            busy = false; failed = problem != null
            said = if (problem == null) "✅ 金鑰可以用\n${maps.usage}" else (problem as? MapsMcp.Failure)?.message ?: "測試失敗，請再試一次。"
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("用你自己的免費金鑰查車程。金鑰只存在這支手機，不會放進備份檔。")
        KmButton("取得免費金鑰", {
            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(GoogleMaps.KEY_PAGE)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                .onFailure { Toast.makeText(ctx.applicationContext, "沒有可以開網頁的 App", Toast.LENGTH_LONG).show() }
        }, Modifier.fillMaxWidth(), icon = "🌐", tone = Tone.OUTLINE)
        OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), label = { Text("貼上金鑰（Maps Demo Key）") }, singleLine = true)
        KmButton(if (key.isBlank() && ready) "移除金鑰" else "儲存並測試", ::save, Modifier.fillMaxWidth(), tone = Tone.FILLED, enabled = !busy && (key.isNotBlank() || ready))
        if (said.isNotEmpty()) Text(said, style = MaterialTheme.typography.bodySmall, color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }
}
