package com.kamaje122.kamaline.ui.screens

import android.Manifest
import android.content.Intent
import android.os.Build
import android.service.notification.NotificationListenerService
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kamaje122.kamaline.core.JobPacks
import com.kamaje122.kamaline.service.LineListenerService
import com.kamaje122.kamaline.ui.MainViewModel
import com.kamaje122.kamaline.ui.common.KmButton
import com.kamaje122.kamaline.ui.common.PhoneSketch
import com.kamaje122.kamaline.ui.common.SketchRow
import com.kamaje122.kamaline.ui.common.Tone
import com.kamaje122.kamaline.ui.theme.LocalKm
import com.kamaje122.kamaline.util.PermissionUtil

/** 第一次開啟的教學，也是之後的健康檢查頁。每一步都有圖。 */
@Composable
fun SetupScreen(vm: MainViewModel, onDone: () -> Unit) {
    val ctx = LocalContext.current; val s = LocalKm.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val connected by LineListenerService.connected.collectAsStateWithLifecycle()
    val line = remember(tick) { PermissionUtil.isLineInstalled(ctx) }
    val access = remember(tick) { PermissionUtil.hasNotificationAccess(ctx) }
    val notify = remember(tick) { PermissionUtil.canNotify(ctx) }
    val battery = remember(tick) { PermissionUtil.ignoresBattery(ctx) }
    var grey by remember { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        tick++; if (!ok) runCatching { ctx.startActivity(PermissionUtil.appNotificationIntent(ctx)) }
    }
    fun open(i: Intent) { runCatching { ctx.startActivity(i) }.onFailure { Toast.makeText(ctx.applicationContext, "這支手機找不到這個設定頁，請到系統設定裡找", Toast.LENGTH_LONG).show() } }

    Page("設定教學", onDone) {
        val ok = listOf(line, access, notify, battery).count { it }
        Text(if (ok == 4) "全部完成，可以開始用了 🎉" else "完成 $ok ／ 4", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("💬 有人傳 LINE　→　👂 KamaLine 記住入口　→　👆 你點一下直達", color = MaterialTheme.colorScheme.onSurfaceVariant)

        Step(1, "手機有裝 LINE", line) {
            Text("找不到 LINE。請先安裝 LINE 並登入。")
        }
        Step(2, "讓 KamaLine 看得到通知", access) {
            Text("按下面的按鈕，把 KM KamaLine 的開關打開。它只會看 LINE 的通知，不看別的 App。")
            PhoneSketch("通知存取權", listOf(SketchRow("KM KamaLine", on = true, ring = true), SketchRow("其他 App", on = false)))
            KmButton("打開設定頁", { open(PermissionUtil.accessDetailIntent(ctx)) }, Modifier.fillMaxWidth(), tone = Tone.FILLED)
            KmButton("開關是灰色的，按不動？", { grey = !grey }, Modifier.fillMaxWidth(), tone = Tone.OUTLINE)
            if (grey) GreyGuide { open(it) }
        }
        Step(3, "讓 KamaLine 可以提醒你", notify) {
            Text("用來發特別鈴聲、入口失效提醒，也用來幫忙記住入口。")
            KmButton("允許通知", { if (Build.VERSION.SDK_INT >= 33) ask.launch(Manifest.permission.POST_NOTIFICATIONS) else open(PermissionUtil.appNotificationIntent(ctx)) }, Modifier.fillMaxWidth(), tone = Tone.FILLED)
        }
        Step(4, "不要讓手機把它關掉", battery) {
            val (brand, steps) = remember { PermissionUtil.batteryGuide() }
            Text("省電功能會在背景把 KamaLine 停掉，訊息就會漏記。${brand}的設定方法：")
            steps.forEachIndexed { i, t -> Text("${i + 1}. $t") }
            PhoneSketch("電池", listOf(SketchRow("KM KamaLine", ring = true), SketchRow("◉ 不受限制"), SketchRow("○ 最佳化", dim = true)))
            KmButton("打開省電設定", { open(PermissionUtil.batteryListIntent()) }, Modifier.fillMaxWidth(), tone = Tone.FILLED)
            KmButton("打開應用程式資訊", { open(PermissionUtil.appInfoIntent(ctx)) }, Modifier.fillMaxWidth(), tone = Tone.OUTLINE)
        }
        if (access && !connected) {
            Block("連線狀態") {
                Text("⚠️ 權限已打開，但手機目前沒有把通知交給 KamaLine。")
                KmButton("重新連線", { NotificationListenerService.requestRebind(PermissionUtil.listenerComponent(ctx)); Toast.makeText(ctx.applicationContext, "已要求重新連線。沒變化的話，把通知存取權關掉再打開", Toast.LENGTH_LONG).show() }, Modifier.fillMaxWidth())
            }
        }
        Block("選你的工作（可略過）") {
            Text("會自動放好常用回覆、關鍵字和分組，之後都能改。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            JobPicker(vm)
        }
        KmButton(if (access) "開始使用" else "先看看，之後再設定", onDone, Modifier.fillMaxWidth(), tone = Tone.FILLED)
        Text("🔒 聊天資料只存在這支手機，不會上傳。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (s.job.isNotEmpty()) Text("目前套用：${s.job}", style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun GreyGuide(open: (Intent) -> Unit) {
    val ctx = LocalContext.current
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("這是 Android 13 以上的保護：從瀏覽器下載的 App 會先鎖住這個開關。照下面三步解開。", fontWeight = FontWeight.Medium)
            Text("① 先點一次灰色的開關，跳出說明後按「確定」")
            PhoneSketch("通知存取權", listOf(SketchRow("KM KamaLine", on = false, dim = true, ring = true)))
            Text("② 到「應用程式資訊」，按右上角的 ⋮，選「允許受限制的設定」")
            PhoneSketch("應用程式資訊", listOf(SketchRow("KM KamaLine"), SketchRow("通知"), SketchRow("權限")), menu = true, popup = "允許受限制的設定")
            KmButton("打開應用程式資訊", { open(PermissionUtil.appInfoIntent(ctx)) }, Modifier.fillMaxWidth(), tone = Tone.FILLED)
            Text("③ 回來再按一次「打開設定頁」，開關就能按了")
            KmButton("打開設定頁", { open(PermissionUtil.accessDetailIntent(ctx)) }, Modifier.fillMaxWidth())
            Text("右上角沒有 ⋮？請先做第 ① 步，它才會出現。", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun Step(n: Int, title: String, done: Boolean, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(if (done) "✅" else "⭕", style = MaterialTheme.typography.headlineSmall)
                Text("$n. $title", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            if (!done) content()
        }
    }
}

/** 選職業，套用前先說明會改什麼。 */
@Composable
fun JobPicker(vm: MainViewModel, expanded: Boolean = false) {
    val s = LocalKm.current; val ctx = LocalContext.current
    var pick by remember { mutableStateOf<String?>(null) }; var all by remember { mutableStateOf(expanded) }
    val list = if (all) JobPacks.all else JobPacks.all.take(6)
    list.chunked(2).forEach { line ->
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            line.forEach { j -> KmButton(j.name, { pick = j.name }, Modifier.weight(1f), tone = if (s.job == j.name) Tone.FILLED else Tone.OUTLINE) }
            if (line.size == 1) Column(Modifier.weight(1f)) {}
        }
    }
    if (!all) TextButton(onClick = { all = true }) { Text("看全部 ${JobPacks.all.size} 種") }
    pick?.let { n ->
        val j = JobPacks.of(n)!!
        ConfirmDialog(
            "套用「${j.name}」？",
            j.summary + "\n\n會加入：\n• 回覆：" + j.templates.joinToString("、") + (if (j.urgent.isEmpty()) "" else "\n• 緊急關鍵字：" + j.urgent.joinToString("、")) +
                (if (j.folders.isEmpty()) "" else "\n• 分組：" + j.folders.joinToString("、") { it.name }) + "\n\n你原本的範本、關鍵字和聊天室都會保留。",
            "套用", { pick = null },
        ) { vm.setSchedule { j.apply(it) }; pick = null; Toast.makeText(ctx.applicationContext, "已套用「${j.name}」", Toast.LENGTH_SHORT).show() }
    }
}
