package com.kamaje122.kamaline.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kamaje122.kamaline.BuildConfig
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.core.AppLock
import com.kamaje122.kamaline.core.AutomationReceiver
import com.kamaje122.kamaline.core.Avatars
import com.kamaje122.kamaline.core.Notifier
import com.kamaje122.kamaline.core.Scheduler
import com.kamaje122.kamaline.data.Alert
import com.kamaje122.kamaline.data.AppSettings
import com.kamaje122.kamaline.data.Backup
import com.kamaje122.kamaline.data.FolderRule
import com.kamaje122.kamaline.data.Sort
import com.kamaje122.kamaline.data.Theme
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.permission.AppPermissions
import com.kamaje122.kamaline.service.LineListenerService
import com.kamaje122.kamaline.ui.BigButtonActivity
import com.kamaje122.kamaline.maps.GoogleMaps
import com.kamaje122.kamaline.ui.MainViewModel
import com.kamaje122.kamaline.ui.MapsKeyDialog
import com.kamaje122.kamaline.ui.common.Clip
import com.kamaje122.kamaline.ui.common.KmButton
import com.kamaje122.kamaline.ui.common.Tone
import com.kamaje122.kamaline.ui.common.agoText
import com.kamaje122.kamaline.ui.common.gap
import com.kamaje122.kamaline.ui.common.hasBiometric
import com.kamaje122.kamaline.ui.common.minuteText
import com.kamaje122.kamaline.ui.theme.LocalKm
import com.kamaje122.kamaline.util.KeyUtil
import com.kamaje122.kamaline.util.PermissionUtil
import com.kamaje122.kamaline.widget.ChatWidget
import com.kamaje122.kamaline.widget.WidgetSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** 設定首頁列出所有分類和目前的值；點進去才改。 */
@Composable
fun SettingsScreen(vm: MainViewModel, section: String, go: (String) -> Unit, onBack: () -> Unit) {
    val s = LocalKm.current
    when (section) {
        "record" -> Page("紀錄與過濾", onBack) { Record(vm, s) }
        "safe" -> Page("防止傳錯人", onBack) { Safe(vm, s) }
        "folders" -> Page("分組與排序", onBack) { Folders(vm, s) }
        "reply" -> Page("快速回覆", onBack) { Reply(vm, s) }
        "alert" -> Page("提醒與鈴聲", onBack) { Alerts(vm, s) }
        "privacy" -> Page("隱私與上鎖", onBack) { Privacy(vm, s) }
        "look" -> Page("外觀與操作", onBack) { Look(vm, s) }
        "desktop" -> Page("桌面與大按鈕", onBack) { Desktop(vm, s) }
        "job" -> Page("職業設定", onBack) { Block("選一種，一次放好") { JobPicker(vm, expanded = true) } }
        "update" -> Page("更新", onBack) { Update(vm, s) }
        "backup" -> Page("備份與換手機", onBack) { BackupSection(vm) }
        "advanced" -> Page("狀態與進階", onBack) { Advanced(vm, s) }
        else -> Page("設定", onBack) { Overview(s, go) }
    }
}

@Composable
private fun Overview(s: AppSettings, go: (String) -> Unit) {
    val ctx = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val connected by LineListenerService.connected.collectAsStateWithLifecycle()
    val checks = remember(tick, connected) {
        listOf(
            "LINE" to PermissionUtil.isLineInstalled(ctx), "看得到通知" to PermissionUtil.hasNotificationAccess(ctx), "連線中" to connected,
            "可以提醒" to PermissionUtil.canNotify(ctx), "不被省電關掉" to PermissionUtil.ignoresBattery(ctx),
        )
    }
    Surface(Modifier.fillMaxWidth().clickable { go("setup") }, shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (checks.all { it.second }) "✅ 一切正常" else "⚠️ 有項目還沒設定，點這裡看圖處理", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(checks.joinToString("　") { (n, ok) -> (if (ok) "🟢" else "🔴") + n })
        }
    }
    fun on(b: Boolean) = if (b) "開" else "關"
    Entry("🗂", "紀錄與過濾", "訊息內容 ${on(s.storePreview)}・群組 ${on(s.includeGroups)}・來電與系統通知 ${if (s.filterNonChat) "不顯示" else "顯示"}・頭像 ${on(s.saveAvatars)}") { go("settings/record") }
    Entry("🛡", "防止傳錯人", "同名提醒 ${on(s.sameNameWarn)}・打開前確認 ${on(s.confirmOpen)}・送出前確認 ${on(s.confirmSend)}・念出名字 ${on(s.speakOnOpen)}") { go("settings/safe") }
    Entry("📁", "分組與排序", "${s.folders.size} 個分組・依${Sort.labels[s.sort]}・自動收起 ${if (s.autoArchiveDays > 0) "${s.autoArchiveDays} 天" else "關"}") { go("settings/folders") }
    Entry("↩️", "快速回覆", "${s.templates.size} 句範本・表情・回完跳下一位 ${on(s.nextAfterReply)}") { go("settings/reply") }
    Entry("🔔", "提醒與鈴聲", "緊急關鍵字 ${s.urgentWords.size} 個・晨報 ${listOf("關", "每天", "每週一")[s.dailyMode]}・靜音時段 ${if (s.quietStart < 0) "關" else minuteText(s.quietStart) + "–" + minuteText(s.quietEnd)}・入口保持 ${on(s.keepEntries)}") { go("settings/alert") }
    Entry("🔒", "隱私與上鎖", "密碼 ${if (s.locked) "已設定" else "沒有"}・遮住訊息 ${on(s.hidePreview)}・匿名 ${on(s.anonymous)}・禁止截圖 ${on(s.secureScreen)}・隱私說明") { go("settings/privacy") }
    Entry("🎨", "外觀與操作", "${Theme.labels[s.theme]}・字 ${(s.fontScale * 100).toInt()}%・單手 ${on(s.oneHand)}・大按鈕 ${on(s.bigButtons)}・雙時區 ${if (s.travelZone.isEmpty()) "關" else "開"}") { go("settings/look") }
    Entry("📱", "桌面與大按鈕", "小工具・快速設定磚・長按圖示・${s.bigCount} 格大按鈕") { go("settings/desktop") }
    Entry("💼", "職業設定", s.job.ifEmpty { "22 種職業，一次放好範本和關鍵字" }) { go("settings/job") }
    val missing = remember(tick) { AppPermissions.missing(ctx) }
    Entry("🔐", "手機權限", if (missing.isEmpty()) "都開好了・每次更新後會檢查" else "⚠️ 還有 ${missing.size} 個沒開：${missing.joinToString("、") { it.title }}") { AppPermissions.open(ctx) }
    Entry("🎁", "更新", "版本 ${BuildConfig.VERSION_NAME}・自動檢查 ${on(s.autoCheckUpdate)}・測試版 ${on(s.betaUpdates)}・簽章指紋") { go("settings/update") }
    Entry("💾", "備份與換手機", "匯出 CSV・備份檔（可加密碼）・匯入・清除資料") { go("settings/backup") }
    Entry("🧰", "狀態與進階", "電力・運作紀錄・自動化工具 ${on(s.automation)}・關於") { go("settings/advanced") }
}

@Composable
private fun Entry(icon: String, title: String, summary: String, onClick: () -> Unit) {
    Surface(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(16.dp, 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Text(icon, style = MaterialTheme.typography.headlineSmall)
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("›", style = MaterialTheme.typography.titleLarge)
        }
    }
}

@Composable
private fun Record(vm: MainViewModel, s: AppSettings) {
    val ctx = LocalContext.current
    var ask by remember { mutableStateOf(false) }
    Block("要記什麼") {
        SwitchRow("記住最後一則訊息", "關掉後，新訊息只留時間", s.storePreview) { v -> vm.set { it.copy(storePreview = v) } }
        SwitchRow("記住頭像", "用來在清單和桌面認人", s.saveAvatars) { v -> vm.set { it.copy(saveAvatars = v) }; if (!v) Avatars.deleteAll(ctx) }
        SwitchRow("包含群組", "關掉後，已經有的群組也會一起隱藏", s.includeGroups) { v -> vm.set { it.copy(includeGroups = v) } }
        SwitchRow("不要顯示來電和系統通知", "LINE 通話、LINE Pay、備份進度這類通知", s.filterNonChat) { v -> vm.set { it.copy(filterNonChat = v) } }
    }
    Block("洗版訊息") {
        ListRow("不要往上跳的字", s.lowWords, "整則只有這些字，或只有貼圖時，不往上跳、不算新訊息") { v -> vm.set { it.copy(lowWords = v) } }
    }
    KmButton("清除所有訊息內容", { ask = true }, Modifier.fillMaxWidth(), tone = Tone.DANGER)
    if (ask) ConfirmDialog("清除所有訊息內容？", "名稱、備註和連結都會留著，只清掉訊息文字。", "清除", { ask = false }) { ctx.km.appScope.launch { ctx.km.repository.clearPreviews() }; ask = false }
}

@Composable
private fun Safe(vm: MainViewModel, s: AppSettings) = Block("打開與送出") {
    SwitchRow("同名時先問我", "分不出是哪一位時，不會直接打開", s.sameNameWarn) { v -> vm.set { it.copy(sameNameWarn = v) } }
    SwitchRow("打開前都先確認", "先顯示名稱、備註和標籤。也可以只對某些人開啟", s.confirmOpen) { v -> vm.set { it.copy(confirmOpen = v) } }
    SwitchRow("送出前都先確認", "會顯示「即將傳給：誰」", s.confirmSend) { v -> vm.set { it.copy(confirmSend = v) } }
    SwitchRow("打開時念出名字", "開車或手忙時用聽的確認", s.speakOnOpen) { v -> vm.set { it.copy(speakOnOpen = v) } }
}

@Composable
private fun Folders(vm: MainViewModel, s: AppSettings) {
    var edit by remember { mutableStateOf<Int?>(null) }; var add by remember { mutableStateOf(false) }
    Block("分組") {
        if (s.folders.isEmpty()) Text("還沒有分組。可以依班級、案子、品牌、危機程度來分。")
        s.folders.forEachIndexed { i, f ->
            ValueRow("📁 ${f.name}", "編輯", listOfNotNull(
                if (f.days != 0) "一二三四五六日".filterIndexed { d, _ -> f.days and (1 shl d) != 0 }.let { "週$it" } else null,
                if (f.start >= 0) "${minuteText(f.start)}–${minuteText(f.end)}" else null, if (f.noPreview) "不存訊息" else null, if (f.dropNextDay) "隔天刪除" else null, if (f.soloInside) "時段內只看這組" else null, if (f.topInside) "排最前" else null,
                if (f.hideOutside) "時段外收起" else null, Alert.labels[f.alert].takeIf { f.alert != 0 }, if (f.endDate > 0) "到 ${java.time.Instant.ofEpochMilli(f.endDate).atZone(java.time.ZoneId.systemDefault()).toLocalDate()}" else null,
            ).joinToString("・")) { edit = i }
        }
        KmButton("新增分組", { add = true }, Modifier.fillMaxWidth(), icon = "＋")
    }
    Block("排序") {
        ChoiceRow("排列方式", Sort.labels.mapIndexed { i, l -> i to l }, s.sort, "選「自己排」後，主畫面會出現上移和下移") { v -> vm.set { it.copy(sort = v) } }
        SwitchRow("最近三位永遠在上面", "", s.recentThree) { v -> vm.set { it.copy(recentThree = v) } }
        ChoiceRow("專注模式", listOf("" to "關閉") + s.folders.map { it.name to "只看「${it.name}」" }, s.focusFolder, "其他先收起來也不出聲，緊急訊息仍會出現") { v -> vm.set { it.copy(focusFolder = v) } }
    }
    Block("自動整理") {
        ChoiceRow("多久沒聯絡要標出來", listOf(0 to "不標", 3 to "3 天", 7 to "7 天", 14 to "14 天", 30 to "30 天", 90 to "90 天"), s.staleDays) { v -> vm.set { it.copy(staleDays = v) } }
        ChoiceRow("太久沒訊息自動收起", listOf(0 to "不收", 30 to "30 天", 60 to "60 天", 90 to "90 天", 180 to "半年", 365 to "一年"), s.autoArchiveDays, "收起來不會刪除，釘選的不受影響") { v -> vm.set { it.copy(autoArchiveDays = v) } }
    }
    if (add) TextDialog("新的分組", "", "例如：EP12、三年二班", { add = false }) { n ->
        if (s.folder(n) == null) vm.set { it.copy(folders = it.folders + FolderRule(n.take(20), Avatars.PALETTE[it.folders.size % 8])) }; add = false
    }
    edit?.let { i -> s.folders.getOrNull(i)?.let { f -> FolderEditor(vm, s, i, f) { edit = null } } }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FolderEditor(vm: MainViewModel, s: AppSettings, index: Int, start: FolderRule, onClose: () -> Unit) {
    val ctx = LocalContext.current
    var f by remember { mutableStateOf(start) }; var remove by remember { mutableStateOf(false) }
    fun moveChats(to: String) = ctx.km.appScope.launch { ctx.km.repository.all().filter { it.folder == start.name }.forEach { c -> ctx.km.repository.edit(c.key) { it.copy(folder = to) } } }
    AlertDialog(
        onDismissRequest = onClose, title = { Text("分組設定") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(f.name, { f = f.copy(name = it.take(20)) }, Modifier.fillMaxWidth(), label = { Text("名稱") }, singleLine = true)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(gap()), verticalArrangement = Arrangement.spacedBy(gap())) { Swatches(f.color) { f = f.copy(color = it) } }
                ChoiceRow("鈴聲", Alert.labels.mapIndexed { i, l -> i to l }, f.alert, "有設時段時，只在時段內出聲") { f = f.copy(alert = it) }
                WindowRow("時段", f.start, f.end, "上班、交班、放學…", ctx) { a, b -> f = f.copy(start = a, end = b) }
                Text("星期幾（都不選就是每天）", style = MaterialTheme.typography.bodySmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    "一二三四五六日".forEachIndexed { d, w -> FilterChip(f.days and (1 shl d) != 0, { f = f.copy(days = f.days xor (1 shl d)) }, { Text("$w") }) }
                }
                SwitchRow(if (f.hasWindow) "時段內排到最前面" else "永遠排到最前面", "", f.topInside) { f = f.copy(topInside = it) }
                if (f.hasWindow) {
                    SwitchRow("時段內只看這一組", "其他先收起來", f.soloInside) { f = f.copy(soloInside = it) }
                    SwitchRow("時段外收起這一組", "有緊急關鍵字仍會出現", f.hideOutside) { f = f.copy(hideOutside = it) }
                }
                SwitchRow("整組不存訊息內容", "只留下時間", f.noPreview) { f = f.copy(noPreview = it) }
                SwitchRow("隔天自動刪除", "適合臨時客人；釘選的不會刪", f.dropNextDay) { f = f.copy(dropNextDay = it) }
                ValueRow("結束日期", if (f.endDate > 0) java.time.Instant.ofEpochMilli(f.endDate).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString() else "沒有", "過了這天，整組自動收起") { pickDate(ctx, f.endDate) { f = f.copy(endDate = it.ms()) } }
                TextButton(onClick = { remove = true }) { Text("刪除這個分組", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(enabled = f.name.isNotBlank() && s.folders.filterIndexed { i, _ -> i != index }.none { it.name == f.name.trim() }, onClick = {
                val done = f.copy(name = f.name.trim())
                vm.set { it.copy(folders = it.folders.mapIndexed { i, o -> if (i == index) done else o }, focusFolder = if (it.focusFolder == start.name) done.name else it.focusFolder) }
                if (done.name != start.name) moveChats(done.name)
                onClose()
            }) { Text("儲存") }
        },
        dismissButton = { TextButton(onClick = onClose) { Text("取消") } },
    )
    if (remove) ConfirmDialog("刪除分組「${start.name}」？", "裡面的聊天室會留著，只是變成沒有分組。", "刪除", { remove = false }) {
        vm.set { it.copy(folders = it.folders.filterIndexed { i, _ -> i != index }, focusFolder = if (it.focusFolder == start.name) "" else it.focusFolder) }
        moveChats(""); onClose()
    }
}

@Composable
private fun Reply(vm: MainViewModel, s: AppSettings) {
    Block("範本") {
        ListRow("常用回覆", s.templates, "可以用的寫法：\n{稱呼} {時間} {日期} {星期}　自動帶入\n{+10分}　十分鐘後的時間\n[地點]　送出前要填的空格\n[箱數:30]　空格的預設值\n[分鐘:5]　可以用 Google 地圖查車程\n1月：新年快樂　只在那個月出現") { v -> vm.set { it.copy(templates = v) } }
        ListRow("常用表情", s.emojis.split(' ').filter { it.isNotBlank() }, "會放在回覆框下方") { v -> vm.set { it.copy(emojis = v.joinToString(" ")) } }
    }
    val ctx = LocalContext.current; var askKey by remember { mutableStateOf(false) }
    val maps = remember(askKey) { GoogleMaps(ctx) }
    Block("查車程") {
        ValueRow("Google 地圖金鑰", if (maps.isReady) "已設定" else "還沒有", maps.usage.ifEmpty { "填「約 [分鐘] 分鐘到」時，自動查好分鐘" }) { askKey = true }
    }
    if (askKey) MapsKeyDialog { askKey = false }
    Block("送出") {
        SwitchRow("送出前都先確認", "會顯示「即將傳給：誰」", s.confirmSend) { v -> vm.set { it.copy(confirmSend = v) } }
        SwitchRow("回完自動跳到下一位", "接著處理下一個待回覆的人", s.nextAfterReply) { v -> vm.set { it.copy(nextAfterReply = v) } }
    }
}

@Composable
private fun Alerts(vm: MainViewModel, s: AppSettings) {
    val ctx = LocalContext.current
    Block("緊急關鍵字") {
        ListRow("看到這些字就標紅、排第一", s.urgentWords, "例如：急、迷路、不舒服、大量傷患") { v -> vm.set { it.copy(urgentWords = v) } }
        ChoiceRow("緊急時的提醒方式", Alert.labels.mapIndexed { i, l -> i to l }, s.urgentAlert) { v -> vm.set { it.copy(urgentAlert = v) } }
    }
    Block("鈴聲") {
        Text("鈴聲要在分組或個別聊天室裡選。按下面可以換成你喜歡的聲音：", style = MaterialTheme.typography.bodySmall)
        listOf(Notifier.CH_NORMAL to "一般提示音", Notifier.CH_SPECIAL to "特別鈴聲", Notifier.CH_VIBRATE to "只震動", Notifier.CH_INSIST to "連續響鈴").forEach { (id, l) ->
            ValueRow(l, "更換") { runCatching { ctx.startActivity(Notifier.channelSettings(ctx, id)) } }
        }
        Text("覺得 LINE 和 KamaLine 重複響？到 LINE 的「設定 → 提醒」關掉 LINE 的聲音，就只會聽到你選的分組。", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 8.dp))
        WindowRow("靜音時段", s.quietStart, s.quietEnd, "這段時間不出聲，緊急關鍵字除外", ctx, "關閉") { a, b -> vm.set { it.copy(quietStart = a, quietEnd = b) } }
    }
    Block("晨報") {
        ChoiceRow("整理昨晚訊息、待回覆、失效入口", listOf(0 to "關閉", 1 to "每天", 2 to "每週一"), s.dailyMode) { v -> vm.setSchedule { it.copy(dailyMode = v) } }
        if (s.dailyMode != 0) ValueRow("時間", minuteText(s.dailyAt)) { pickTime(ctx, s.dailyAt) { m -> vm.setSchedule { it.copy(dailyAt = m) } } }
        KmButton("現在看一次", { ctx.km.appScope.launch { Scheduler.daily(ctx.km) }; Toast.makeText(ctx.applicationContext, "有需要注意的事，會出現在通知欄", Toast.LENGTH_SHORT).show() }, Modifier.fillMaxWidth())
    }
    Block("入口保持") {
        SwitchRow("幫忙記住入口", "通知欄會有一則安靜的通知。App 被關掉後入口還在；點它也能一鍵回到 KamaLine", s.keepEntries) { v -> vm.setSchedule { it.copy(keepEntries = v) } }
    }
}

@Composable
private fun Privacy(vm: MainViewModel, s: AppSettings) {
    val ctx = LocalContext.current; var pin by remember { mutableStateOf(false) }; var off by remember { mutableStateOf(false) }
    Block("上鎖") {
        if (!s.locked) KmButton("設定密碼", { pin = true }, Modifier.fillMaxWidth(), icon = "🔒", tone = Tone.FILLED)
        else {
            ValueRow("密碼", "已設定", "忘記密碼時，只能清除 App 資料重來") { pin = true }
            if (hasBiometric(ctx)) SwitchRow("用指紋或臉部解鎖", "", s.biometric) { v -> vm.set { it.copy(biometric = v) } }
            ChoiceRow("離開多久後上鎖", listOf(0 to "馬上", 60 to "1 分鐘", 300 to "5 分鐘"), s.lockAfterSec) { v -> vm.set { it.copy(lockAfterSec = v) } }
            ChoiceRow("一直輸錯密碼時", listOf(0 to "只延長等待", 10 to "錯 10 次清空資料", 20 to "錯 20 次清空資料"), s.wipeAfterFails, "清空後無法復原，請先備份") { v -> vm.set { it.copy(wipeAfterFails = v) } }
            KmButton("關閉密碼", { off = true }, Modifier.fillMaxWidth(), tone = Tone.OUTLINE)
        }
    }
    Block("畫面") {
        SwitchRow("遮住訊息內容", "投影或借手機給別人看時使用；主畫面的眼睛按鈕也能切換", s.hidePreview) { v -> vm.set { it.copy(hidePreview = v) } }
        SwitchRow("匿名模式", "所有地方只顯示代號，不顯示名字、頭像和訊息", s.anonymous) { v -> vm.set { it.copy(anonymous = v) } }
        SwitchRow("禁止截圖和錄影", "最近使用的 App 畫面也看不到內容", s.secureScreen) { v -> vm.set { it.copy(secureScreen = v) } }
    }
    Block("自動清除") {
        ChoiceRow("訊息內容", listOf(0 to "不清除", 1 to "隔天清除", 7 to "7 天後", 30 to "30 天後"), s.clearPreviewDays) { v -> vm.set { it.copy(clearPreviewDays = v) } }
        ChoiceRow("整個聊天室紀錄", listOf(0 to "不刪除", 90 to "三個月沒訊息就刪除", 180 to "半年沒訊息就刪除", 365 to "一年沒訊息就刪除"), s.deleteDays, "釘選的不會刪除") { v -> vm.set { it.copy(deleteDays = v) } }
    }
    Block("隱私說明") {
        Text(PRIVACY, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(vertical = 8.dp))
    }
    if (pin) PinDialog({ pin = false }) { p ->
        pin = false; ctx.km.appScope.launch(Dispatchers.Default) { val h = AppLock.hash(p); AppLock.unlocked.value = true; vm.set { it.copy(pinHash = h) } }
    }
    if (off) ConfirmDialog("關閉密碼？", "之後打開 KamaLine 不需要密碼。", "關閉", { off = false }) { vm.set { it.copy(pinHash = "") }; off = false }
}

private const val PRIVACY = """📱 資料放哪裡
名稱、備註、訊息內容、頭像都只存在這支手機的 KamaLine 裡，沒有帳號，也沒有伺服器。

🌐 什麼時候會連網
「檢查更新」會連到 GitHub 下載新版。你按「查車程」時，會把你填的出發地和目的地交給 Google 地圖（用你自己的金鑰）。除了這兩件事都不連網，聊天資料不會送出去。

📍 定位
只有查車程選「現在位置」時，才問手機一次。不會在背景取得，也不會記下來。

🔗 連結裡有什麼
只有一個代號，沒有名字和訊息。代號放在網址 # 後面，瀏覽器不會把它送到網站。

👀 看得到什麼
只讀 LINE 的通知。其他 App 的通知會直接略過。

🗣 會交給別的 App 的東西
只有你自己按下去時：翻譯會把那則訊息交給翻譯 App，語音輸入交給手機的語音服務，分享和行事曆會附上連結。

🗑 怎麼刪除
「備份與換手機」可以清除全部資料。移除 App 也會一起刪除。"""

@Composable
private fun PinDialog(onDismiss: () -> Unit, onOk: (String) -> Unit) {
    var a by remember { mutableStateOf("") }; var b by remember { mutableStateOf("") }
    val number = KeyboardOptions(keyboardType = KeyboardType.NumberPassword)
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("設定密碼") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(a, { a = it.filter(Char::isDigit).take(12) }, label = { Text("4 到 12 位數字") }, singleLine = true, keyboardOptions = number, visualTransformation = PasswordVisualTransformation())
                OutlinedTextField(b, { b = it.filter(Char::isDigit).take(12) }, label = { Text("再輸入一次") }, singleLine = true, keyboardOptions = number, visualTransformation = PasswordVisualTransformation(), isError = b.isNotEmpty() && !a.startsWith(b))
            }
        },
        confirmButton = { TextButton(enabled = a.length >= 4 && a == b, onClick = { onOk(a) }) { Text("設定") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Look(vm: MainViewModel, s: AppSettings) {
    Block("顏色") {
        ChoiceRow("主題", Theme.labels.mapIndexed { i, l -> i to l }, s.theme) { v -> vm.set { it.copy(theme = v) } }
        Text("主題色")
        FlowRow(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(gap()), verticalArrangement = Arrangement.spacedBy(gap())) { Swatches(s.accent) { c -> vm.set { it.copy(accent = c) } } }
    }
    Block("大小與位置") {
        ChoiceRow("字的大小", listOf(0.9f to "小", 1f to "標準", 1.15f to "大", 1.3f to "特大", 1.5f to "超大"), s.fontScale) { v -> vm.set { it.copy(fontScale = v) } }
        SwitchRow("大按鈕", "按鈕和間距都加大，戴手套也好按", s.bigButtons) { v -> vm.set { it.copy(bigButtons = v) } }
        SwitchRow("精簡清單", "一人一行，一頁看更多", s.compact) { v -> vm.set { it.copy(compact = v) } }
        SwitchRow("單手操作", "搜尋和分組移到畫面下方", s.oneHand) { v -> vm.set { it.copy(oneHand = v) } }
    }
    Block("回饋") {
        SwitchRow("按下去會震動", "", s.haptics) { v -> vm.set { it.copy(haptics = v) } }
        SwitchRow("長按念出說明", "長按按鈕或聊天室，會用說的告訴你", s.speakHelp) { v -> vm.set { it.copy(speakHelp = v) } }
    }
    Block("旅行") {
        ChoiceRow("同時顯示當地時間", listOf("" to "關閉") + ZONES, s.travelZone) { v -> vm.set { it.copy(travelZone = v) } }
    }
}

private val ZONES = listOf(
    "Asia/Tokyo" to "日本", "Asia/Seoul" to "韓國", "Asia/Bangkok" to "泰國", "Asia/Ho_Chi_Minh" to "越南", "Asia/Singapore" to "新加坡、馬來西亞", "Asia/Dubai" to "杜拜",
    "Europe/Istanbul" to "土耳其", "Europe/Paris" to "西歐（法、德、義、西）", "Europe/London" to "英國", "Europe/Athens" to "希臘", "Africa/Cairo" to "埃及",
    "America/New_York" to "美國東岸", "America/Los_Angeles" to "美國西岸", "Australia/Sydney" to "雪梨", "Pacific/Auckland" to "紐西蘭",
)

@Composable
private fun Desktop(vm: MainViewModel, s: AppSettings) {
    val ctx = LocalContext.current; val chats by vm.chats.collectAsStateWithLifecycle()
    val people = chats.filter { !it.archived }.map { it.key to ctx.km.nameOf(it, s) }
    var tileText by remember { mutableStateOf(false) }
    Block("桌面") {
        KmButton("加入小工具", { if (!ChatWidget.requestPin(ctx)) Toast.makeText(ctx.applicationContext, "請長按桌面空白處 → 小工具 → KM KamaLine", Toast.LENGTH_LONG).show() }, Modifier.fillMaxWidth(), icon = "🧩", tone = Tone.FILLED)
        Text("可以放釘選的人、某個分組、今天的預約，或只放一個大按鈕。放好後可以拉大縮小。", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp))
        SwitchRow("長按圖示列出聊天室", "設了密碼時會自動停用", s.launcherShortcuts) { v -> vm.set { it.copy(launcherShortcuts = v) } }
        ChoiceRow("快速設定磚要開誰", listOf("" to "大按鈕模式") + people, s.tileKey, "下拉通知欄 → 編輯 → 加入「KM 直達」") { v -> vm.set { it.copy(tileKey = v) } }
        if (s.tileKey.isNotEmpty()) {
            ValueRow("按磚塊直接送出", s.tileText.ifEmpty { "關閉" }, "不出聲的快速回報：按一下就送出這句話，不會打開畫面") { tileText = true }
            if (tileText) TextDialog("按磚塊要送出什麼？", s.tileText, "例如：{時間} 回報平安", { tileText = false }, allowEmpty = true, note = "留空白就是打開聊天室") { t -> vm.set { it.copy(tileText = t) }; tileText = false }
        }
    }
    Block("大按鈕模式") {
        ChoiceRow("放誰", listOf("" to "釘選的聊天室", WidgetSource.RECENT to "最新訊息", WidgetSource.TODAY to "今天的預約") + s.folders.map { "f:${it.name}" to "分組：${it.name}" }, s.bigSource) { v -> vm.set { it.copy(bigSource = v) } }
        ChoiceRow("幾格", listOf(2 to "2 格", 4 to "4 格", 6 to "6 格"), s.bigCount) { v -> vm.set { it.copy(bigCount = v) } }
        SwitchRow("螢幕保持不關", "", s.bigKeepOn) { v -> vm.set { it.copy(bigKeepOn = v) } }
        KmButton("打開看看", { ctx.startActivity(Intent(ctx, BigButtonActivity::class.java)) }, Modifier.fillMaxWidth(), icon = "🔲")
    }
}

@Composable
private fun Update(vm: MainViewModel, s: AppSettings) {
    val ctx = LocalContext.current; val sig = remember { ctx.km.updater.signature() }
    UpdateCard(vm)
    Block("更新設定") {
        SwitchRow("打開 App 時自動檢查", "", s.autoCheckUpdate) { v -> vm.set { it.copy(autoCheckUpdate = v) } }
        SwitchRow("也接收測試版", "比較早拿到新功能，但可能有小問題", s.betaUpdates) { v -> vm.set { it.copy(betaUpdates = v) }; vm.checkUpdate() }
    }
    Block("簽章指紋（SHA-256）") {
        Text("和下載頁上的一樣，就代表 App 沒有被換過。", style = MaterialTheme.typography.bodySmall)
        SelectionContainer { Text(sig, style = MaterialTheme.typography.bodySmall) }
        KmButton("打開下載頁對照", { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.UPDATE_REPO}"))) }, Modifier.fillMaxWidth())
    }
}

@Composable
private fun BackupSection(vm: MainViewModel) {
    val ctx = LocalContext.current; val app = ctx.km; val scope = rememberCoroutineScope()
    var password by remember { mutableStateOf("") }; var askExport by remember { mutableStateOf(false) }; var wipe by remember { mutableStateOf(false) }
    var pending by remember { mutableStateOf<Uri?>(null) }; var error by remember { mutableStateOf("") }
    fun toast(t: String) = Toast.makeText(ctx.applicationContext, t, Toast.LENGTH_LONG).show()
    val today = LocalDate.now().toString()
    fun write(uri: Uri, make: suspend () -> String) = scope.launch {
        val ok = withContext(Dispatchers.IO) { runCatching { ctx.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(make().toByteArray()) } }.isSuccess }
        toast(if (ok) "已存好" else "存檔失敗，請換個位置再試")
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { u -> u?.let { write(it) { Backup.csv(app.repository.all(), { c -> app.nameOf(c) }) } } }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u ->
        val p = password; password = ""
        u?.let { write(it) { Backup.export(app.repository.all(), app.repository.allAliases(), app.settings.current, p) } }
    }
    fun load(uri: Uri, pass: String) = scope.launch {
        val r = withContext(Dispatchers.IO) {
            runCatching {
                val text = ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                Backup.import(text, pass).also { b ->
                    app.repository.import(b.chats, b.aliases)
                    b.settings?.let { n -> app.settings.update { old -> n.copy(pinHash = old.pinHash, automation = old.automation, automationToken = old.automationToken, setupDone = true) } }
                }
            }
        }
        r.onSuccess { pending = null; error = ""; Scheduler.apply(app); app.surfaces.refresh(); toast("已匯入 ${it.chats.size} 個聊天室。等對方傳訊息後就能直接打開") }
            .onFailure { e ->
                when (e) {
                    is Backup.NeedPassword -> { pending = uri; error = "" }
                    is Backup.BadPassword -> { pending = uri; error = e.message!! }
                    else -> { pending = null; toast(if (e is IllegalArgumentException && e.message?.contains("KamaLine") == true) e.message!! else "讀不到這個檔案") }
                }
            }
    }
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u -> u?.let { load(it, "") } }

    Block("換手機或兩支手機同步") {
        Text("舊手機　→　📦 備份檔　→　新手機", fontWeight = FontWeight.Medium, modifier = Modifier.padding(vertical = 8.dp))
        KmButton("匯出備份檔", { askExport = true }, Modifier.fillMaxWidth(), icon = "📤", tone = Tone.FILLED)
        Text("包含名稱、備註、分組、範本和設定。不含訊息內容和密碼。", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp))
        KmButton("匯入備份檔", { open.launch(arrayOf("application/json", "text/*", "application/octet-stream")) }, Modifier.fillMaxWidth(), icon = "📥")
        Text("匯入會合併，不會刪掉現有的聊天室。", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp))
    }
    Block("對照表") {
        KmButton("匯出 CSV", { csv.launch("KamaLine-$today.csv") }, Modifier.fillMaxWidth(), icon = "📊")
        Text("名稱、連結、備註、最後聯絡日，可以用 Excel 或 Google 試算表打開。CSV 不能加密碼，請小心保管。", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp))
    }
    KmButton("清除所有資料", { wipe = true }, Modifier.fillMaxWidth(), icon = "🗑", tone = Tone.DANGER)

    if (askExport) AlertDialog(
        onDismissRequest = { askExport = false }, title = { Text("要加密碼嗎？") },
        text = { OutlinedTextField(password, { password = it }, label = { Text("密碼（可不填）") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), supportingText = { Text("有客戶或個案資料時建議加。忘記密碼就打不開") }) },
        confirmButton = { TextButton(onClick = { askExport = false; json.launch("KamaLine-備份-$today.json") }) { Text("匯出") } },
        dismissButton = { TextButton(onClick = { askExport = false; password = "" }) { Text("取消") } },
    )
    pending?.let { u ->
        var p by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { pending = null }, title = { Text("這個備份檔有密碼") },
            text = { OutlinedTextField(p, { p = it }, label = { Text("密碼") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), isError = error.isNotEmpty(), supportingText = { Text(error) }) },
            confirmButton = { TextButton(enabled = p.isNotEmpty(), onClick = { load(u, p) }) { Text("打開") } }, dismissButton = { TextButton(onClick = { pending = null }) { Text("取消") } },
        )
    }
    if (wipe) AlertDialog(
        onDismissRequest = { wipe = false }, title = { Text("清除所有資料？") }, text = { Text("聊天室、備註、連結代號、桌面捷徑、Google 地圖金鑰全部清掉，無法復原。貼在 Notion 的連結也會失效。\n\n建議先匯出備份檔。") },
        confirmButton = { TextButton(onClick = { wipe = false; app.appScope.launch { app.clearAll() }; toast("已清除") }) { Text("直接清除", color = MaterialTheme.colorScheme.error) } },
        dismissButton = { Row { TextButton(onClick = { wipe = false }) { Text("取消") }; TextButton(onClick = { wipe = false; askExport = true }) { Text("先匯出") } } },
    )
}

@Composable
private fun Advanced(vm: MainViewModel, s: AppSettings) {
    val ctx = LocalContext.current; val app = ctx.km
    val chats by vm.chats.collectAsStateWithLifecycle(); val keys by ChatIntentCache.availableKeys.collectAsStateWithLifecycle()
    val connected by LineListenerService.connected.collectAsStateWithLifecycle()
    Block("電力") {
        Text("KamaLine 沒有常駐程式，只有 LINE 來訊時才動一下。這次啟動後處理了 ${app.inbox.handled} 則，略過 ${app.inbox.skipped} 則。", modifier = Modifier.padding(vertical = 8.dp))
        KmButton("看手機統計的耗電量", { runCatching { ctx.startActivity(PermissionUtil.appInfoIntent(ctx)) } }, Modifier.fillMaxWidth(), icon = "🔋")
        Text("進去後點「電池」。Android 不讓 App 自己讀耗電數字。", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 6.dp))
    }
    Block("運作紀錄") {
        val report = buildString {
            appendLine("版本 ${BuildConfig.VERSION_NAME}（Android ${android.os.Build.VERSION.RELEASE}，${android.os.Build.MANUFACTURER}）")
            appendLine("監聽服務：" + if (connected) "連線中" else "沒有連線")
            appendLine("聊天室 ${chats.size} 個，有入口 ${keys.size} 個")
            val src = chats.groupingBy { it.keySource }.eachCount()
            appendLine("代號來源：識別碼 ${src["SHORTCUT_ID"] ?: 0}、群組名 ${src["CONVERSATION_TITLE"] ?: 0}、人名 ${src["TITLE"] ?: 0}")
            append("最後收到：" + agoText(chats.maxOfOrNull { it.lastSeenAt } ?: 0))
        }
        Text(report, modifier = Modifier.padding(vertical = 8.dp))
        KmButton("複製（不含姓名和訊息）", { Clip.copy(ctx, report, "已複製") }, Modifier.fillMaxWidth())
    }
    Block("自動化工具（Tasker 等）") {
        SwitchRow("允許其他 App 請 KamaLine 送訊息", "要帶下面的密語才會動作", s.automation) { v -> vm.set { it.copy(automation = v, automationToken = it.automationToken.ifEmpty { KeyUtil.randomCode(20) }) } }
        if (s.automation) {
            Text("傳送廣播（Broadcast）\n動作：${AutomationReceiver.ACTION}\n套件：${ctx.packageName}\n附加資料：token、c（連結代號）、text", style = MaterialTheme.typography.bodySmall)
            Row(Modifier.padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(gap())) {
                KmButton("複製密語", { Clip.copy(ctx, s.automationToken, "已複製密語", sensitive = true) }, tone = Tone.OUTLINE)
                KmButton("換一組", { vm.set { it.copy(automationToken = KeyUtil.randomCode(20)) } }, tone = Tone.OUTLINE)
            }
            Text("只想打開聊天室的話，讓工具打開 kamaline://open?c=代號 就可以，不需要密語。", style = MaterialTheme.typography.bodySmall)
        }
    }
    Block("關於") { Text("KM KamaLine ${BuildConfig.VERSION_NAME}\n不是 LINE 官方 App。沒有使用無障礙服務，也不會登入你的 LINE 帳號。", modifier = Modifier.padding(vertical = 8.dp)) }
}
