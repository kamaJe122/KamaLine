package com.kamaje122.kamaline.ui.screens

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.view.HapticFeedbackConstants
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kamaje122.kamaline.core.Speaker
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.data.ChatRow
import com.kamaje122.kamaline.data.Filter
import com.kamaje122.kamaline.data.Sort
import com.kamaje122.kamaline.data.Status
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.service.LineListenerService
import com.kamaje122.kamaline.ui.BigButtonActivity
import com.kamaje122.kamaline.ui.HomeState
import com.kamaje122.kamaline.ui.MainViewModel
import com.kamaje122.kamaline.ui.OpenChatActivity
import com.kamaje122.kamaline.ui.QuickReplyActivity
import com.kamaje122.kamaline.ui.common.Avatar
import com.kamaje122.kamaline.ui.common.KmButton
import com.kamaje122.kamaline.ui.common.Pill
import com.kamaje122.kamaline.ui.common.Tone
import com.kamaje122.kamaline.ui.common.agoText
import com.kamaje122.kamaline.ui.common.dueText
import com.kamaje122.kamaline.ui.common.gap
import com.kamaje122.kamaline.ui.theme.KmAmber
import com.kamaje122.kamaline.ui.theme.KmGreen
import com.kamaje122.kamaline.ui.theme.KmRed
import com.kamaje122.kamaline.ui.theme.LocalKm
import com.kamaje122.kamaline.update.UpdateState
import com.kamaje122.kamaline.util.LinkBuilder
import com.kamaje122.kamaline.util.PermissionUtil
import kotlinx.coroutines.delay
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

fun openChat(activity: Activity, key: String) = activity.startActivity(
    Intent(activity, OpenChatActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse(LinkBuilder.openLink(key))),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: MainViewModel, go: (String) -> Unit) {
    val ctx = LocalContext.current; val s = LocalKm.current
    val home by vm.home.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val undo by vm.undo.collectAsStateWithLifecycle()
    var sheet by rememberSaveable { mutableStateOf<String?>(null) }
    val snack = remember { SnackbarHostState() }
    LaunchedEffect(undo) {
        if (undo.isEmpty()) return@LaunchedEffect
        val label = if (undo.size == 1) "已刪除「${ctx.km.nameOf(undo[0], s)}」" else "已刪除 ${undo.size} 個聊天室"
        if (snack.showSnackbar(label, "復原", duration = SnackbarDuration.Long) == SnackbarResult.ActionPerformed) vm.undoDelete()
        else vm.undo.value = emptyList()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(if (selected.isEmpty()) "KM KamaLine" else "已選 ${selected.size} 個", fontWeight = FontWeight.Bold)
                        if (selected.isEmpty() && home.rows != null) Text("🟢 ${home.available} 個可直接打開　共 ${home.total} 個", style = MaterialTheme.typography.bodySmall)
                    }
                },
                actions = {
                    if (selected.isEmpty()) {
                        TopIcon(if (s.hidePreview) "🙈" else "👁", if (s.hidePreview) "顯示訊息內容" else "遮住訊息內容") { vm.set { it.copy(hidePreview = !it.hidePreview) } }
                        TopIcon("🔲", "大按鈕模式") { ctx.startActivity(Intent(ctx, BigButtonActivity::class.java)) }
                        TopIcon("⚙️", "設定") { go("settings") }
                    } else {
                        TextButton(onClick = { vm.selected.value = home.rows.orEmpty().map { it.chat.key }.toSet() }) { Text("全選") }
                        TextButton(onClick = { vm.selected.value = emptySet() }) { Text("取消") }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snack) },
        bottomBar = {
            when {
                selected.isNotEmpty() -> SelectionBar(vm, home, selected, go)
                s.oneHand -> Surface(tonalElevation = 3.dp) { Column(Modifier.navigationBarsPadding().padding(12.dp, 6.dp)) { Filters(vm, home); Search(vm) } }
            }
        },
    ) { pad ->
        LazyVerticalGrid(
            GridCells.Adaptive(330.dp), Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(12.dp, 4.dp, 12.dp, 32.dp),
            horizontalArrangement = Arrangement.spacedBy(gap()), verticalArrangement = Arrangement.spacedBy(if (s.compact) 4.dp else gap()),
        ) {
            item(key = "top", span = { GridItemSpan(maxLineSpan) }) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Banners(vm, go)
                    if (s.travelZone.isNotEmpty()) TwoClocks(s.travelZone)
                    if (!s.oneHand) { Search(vm); Filters(vm, home) }
                }
            }
            val rows = home.rows
            when {
                rows == null -> item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(Modifier.fillMaxWidth().padding(48.dp), horizontalAlignment = Alignment.CenterHorizontally) { CircularProgressIndicator(); Text("載入中…", Modifier.padding(16.dp)) }
                }
                rows.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) { Empty(vm, home, go) }
                else -> items(rows, key = { it.chat.key }) { r ->
                    ChatCard(
                        r, selected = r.chat.key in selected, selecting = selected.isNotEmpty(),
                        onClick = { if (selected.isNotEmpty()) vm.toggleSelect(r.chat.key) else openChat(ctx as Activity, r.chat.key) },
                        onSelect = { vm.toggleSelect(r.chat.key) },
                        onReply = { ctx.startActivity(QuickReplyActivity.intent(ctx, r.chat.key)) },
                        onMore = { sheet = r.chat.key },
                        onMove = if (s.sort == Sort.CUSTOM && selected.isEmpty()) ({ by -> vm.move(rows, r.chat.key, by) }) else null,
                    )
                }
            }
            if (home.hidden > 0 && !rows.isNullOrEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                TextButton(onClick = { vm.filter.value = Filter.Archived }) { Text("另外有 ${home.hidden} 個聊天室依你的分組時段或設定先收起來") }
            }
        }
    }
    sheet?.let { k -> home.rows?.firstOrNull { it.chat.key == k }?.let { r -> ChatSheet(vm, r, go, onClose = { sheet = null }) } ?: run { sheet = null } }
}

@Composable
private fun TopIcon(icon: String, desc: String, onClick: () -> Unit) =
    IconButton(onClick, Modifier.semantics { contentDescription = desc }) { Text(icon, style = MaterialTheme.typography.titleLarge) }

@Composable
private fun Search(vm: MainViewModel) {
    val q by vm.query.collectAsStateWithLifecycle()
    OutlinedTextField(
        q, { vm.query.value = it }, Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(18.dp),
        placeholder = { Text("搜尋名稱、備註、標籤、訊息") }, leadingIcon = { Text("🔍") },
        trailingIcon = { if (q.isNotEmpty()) TextButton(onClick = { vm.query.value = "" }) { Text("清除") } },
    )
}

@Composable
private fun Filters(vm: MainViewModel, h: HomeState) {
    val f by vm.filter.collectAsStateWithLifecycle()
    val folders by vm.folderNames.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(gap())) {
        @Composable fun chip(label: String, x: Filter) = FilterChip(f == x, { vm.filter.value = if (f == x) Filter.All else x }, { Text(label) })
        chip("全部", Filter.All)
        if (h.waiting > 0 || f == Filter.Waiting) chip("待回覆 ${h.waiting}", Filter.Waiting)
        if (h.today > 0 || f == Filter.Today) chip("📅 今天 ${h.today}", Filter.Today)
        folders.forEach { n -> chip("📁 $n ${h.perFolder[n] ?: 0}", Filter.Folder(n)) }
        if (h.lost > 0 || f == Filter.Lost) chip("🔴 等訊息 ${h.lost}", Filter.Lost)
        if (h.stale > 0 || f == Filter.Stale) chip("💤 ${LocalKm.current.staleDays} 天沒聯絡 ${h.stale}", Filter.Stale)
        if (h.archived > 0 || f == Filter.Archived) chip("🗄 收起來 ${h.archived}", Filter.Archived)
    }
}

/** 上方提示：權限、服務中斷、有新版。 */
@Composable
private fun Banners(vm: MainViewModel, go: (String) -> Unit) {
    val ctx = LocalContext.current; val s = LocalKm.current
    var access by remember { mutableStateOf(PermissionUtil.hasNotificationAccess(ctx)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { access = PermissionUtil.hasNotificationAccess(ctx) }
    val connected by LineListenerService.connected.collectAsStateWithLifecycle()
    var late by remember { mutableStateOf(false) }
    LaunchedEffect(connected, access) { late = false; if (access && !connected) { delay(5_000); late = true } }
    val update by vm.updateState.collectAsStateWithLifecycle()
    if (!access) Banner("🔔 還差一步", "打開通知權限後，LINE 聊天室才會出現在這裡。", "看圖一步一步做") { go("setup") }
    else if (late) Banner("⚠️ 手機把 KamaLine 停掉了", "現在收不到新訊息，請重新連線。", "重新連線") {
        android.service.notification.NotificationListenerService.requestRebind(PermissionUtil.listenerComponent(ctx)); go("setup")
    }
    (update as? UpdateState.Available)?.let { Banner("🎁 有新版本 ${it.info.versionName}", "按一下看更新內容。", "去更新") { go("settings/update") } }
    if (s.focusFolder.isNotEmpty()) Banner("🎯 專注模式：只看「${s.focusFolder}」", "其他聊天室先收起來，有緊急訊息仍會出現。", "結束專注") { vm.set { it.copy(focusFolder = "") } }
}

@Composable
private fun Banner(title: String, body: String, action: String, onClick: () -> Unit) {
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.primaryContainer, contentColor = MaterialTheme.colorScheme.onPrimaryContainer) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(body)
            KmButton(action, onClick, Modifier.fillMaxWidth(), tone = Tone.FILLED)
        }
    }
}

@Composable
private fun TwoClocks(zone: String) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { delay(15_000); now = System.currentTimeMillis() } }
    val fmt = DateTimeFormatter.ofPattern("M/d HH:mm")
    val t = java.time.Instant.ofEpochMilli(now)
    val there = runCatching { ZonedDateTime.ofInstant(t, ZoneId.of(zone)).format(fmt) }.getOrDefault("—")
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(16.dp, 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("🇹🇼 台灣 ${ZonedDateTime.ofInstant(t, ZoneId.of("Asia/Taipei")).format(fmt)}"); Text("🧭 ${zone.substringAfterLast('/').replace('_', ' ')} $there")
        }
    }
}

@Composable
private fun Empty(vm: MainViewModel, h: HomeState, go: (String) -> Unit) {
    val q by vm.query.collectAsStateWithLifecycle(); val f by vm.filter.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        when {
            q.isNotBlank() -> { Text("🔍", style = MaterialTheme.typography.displaySmall); Text("找不到「$q」") }
            f != Filter.All -> { Text("🍃", style = MaterialTheme.typography.displaySmall); Text("這裡目前沒有聊天室"); KmButton("看全部", { vm.filter.value = Filter.All }) }
            h.total > 0 -> { Text("🗄", style = MaterialTheme.typography.displaySmall); Text("聊天室都依設定先收起來了", textAlign = TextAlign.Center); KmButton("看收起來的", { vm.filter.value = Filter.Archived }) }
            else -> {
                Text("💬", style = MaterialTheme.typography.displaySmall)
                Text("等第一則 LINE 訊息", style = MaterialTheme.typography.titleMedium)
                Text("只要有人傳 LINE 給你，他就會自動出現在這裡。可以先請家人傳一句話試試看。", textAlign = TextAlign.Center)
                KmButton("檢查設定", { go("setup") })
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ChatCard(
    r: ChatRow, selected: Boolean, selecting: Boolean, onClick: () -> Unit, onSelect: () -> Unit, onReply: () -> Unit, onMore: () -> Unit, onMove: ((Int) -> Unit)?,
) {
    val ctx = LocalContext.current; val s = LocalKm.current; val c = r.chat; val view = LocalView.current
    val name = ctx.km.nameOf(c, s); val scheme = MaterialTheme.colorScheme
    val urgentBg = if (s.theme == com.kamaje122.kamaline.data.Theme.RED) scheme.errorContainer else KmRed.copy(alpha = .18f)
    val bg = when { selected -> scheme.primaryContainer; c.urgent -> urgentBg; r.birthday -> KmAmber.copy(alpha = .2f); else -> scheme.surfaceContainer }
    val labelled = s.bigButtons || s.speakHelp || onMove != null
    val state = when { !r.available -> "🔴 請等對方傳訊息"; c.needsChoice && s.sameNameWarn -> "🟡 同名，打開前會先問"; else -> "🟢 可以直接打開" }
    Surface(
        Modifier.fillMaxWidth().combinedClickable(
            onClickLabel = "打開聊天室", onLongClickLabel = if (s.speakHelp) "念出內容" else "選取",
            onLongClick = { if (s.speakHelp && !selecting) Speaker.say(ctx, "$name，${state.drop(2)}" + if (s.hidePreview) "" else "，" + c.lastPreview.orEmpty()) else onSelect() },
            onClick = { if (s.haptics) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); onClick() },
        ),
        shape = RoundedCornerShape(if (s.compact) 12.dp else 20.dp), color = bg,
    ) {
        Row(Modifier.heightIn(min = if (s.bigButtons) 72.dp else 48.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(6.dp).heightIn(min = if (s.compact) 48.dp else 72.dp).background(Color(if (c.color != 0) c.color else r.folderColor)))
            Row(Modifier.padding(10.dp, if (s.compact) 4.dp else 12.dp).weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                if (selecting) Checkbox(selected, { onSelect() })
                BadgedBox({ if (c.unread > 0) Count(c.unread) }) { Avatar(c, if (s.compact) 34.dp else 52.dp) }
                if (s.compact) {
                    Text((if (r.available) "" else "🔴 ") + name, Modifier.weight(1f), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(agoText(c.lastSeenAt), style = MaterialTheme.typography.labelSmall)
                    IconButton(onReply, Modifier.semantics { contentDescription = "快速回覆 $name" }) { Text("↩️") }
                    IconButton(onMore, Modifier.semantics { contentDescription = "$name 更多" }) { Text("⋯") }
                } else Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    // 名稱完整顯示不截斷，長相相近的公司或團名才分得出來
                    Text((if (c.pinned) "📌 " else "") + name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    val pills = buildList {
                        if (r.sameName) add("⚠️ 同名" + (c.phone.ifEmpty { c.note.take(8) }).let { if (it.isEmpty()) "" else "：$it" } to KmAmber)
                        if (c.urgent) add("緊急" to KmRed)
                        if (r.birthday) add("🎂 今天生日" to KmAmber)
                        if (c.status != Status.NONE) add(Status.labels[c.status] to (if (c.status == Status.DONE) KmGreen else KmAmber))
                        if (c.dueAt > 0) add(dueText(c.dueAt) to (if (r.dueToday) KmRed else Color.Gray))
                        if (c.folder.isNotEmpty()) add("📁 ${c.folder}" to Color(if (r.folderColor != 0) r.folderColor else 0xFF888888.toInt()))
                        c.tagList.forEach { add("#$it" to Color.Gray) }
                        if (r.stale) add("💤 ${agoText(maxOf(c.lastSeenAt, c.lastRepliedAt))}" to Color.Gray)
                    }
                    if (pills.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { pills.forEach { (t, col) -> Pill(t, col) } }
                    if (c.note.isNotBlank()) Text("📝 ${c.note}", style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    if (!s.hidePreview && !s.anonymous) c.lastPreview?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis) }
                    val count = if (c.todayCount > 1 && c.todayDate == java.time.LocalDate.now().toString()) "　今天 ${c.todayCount} 則" else ""
                    Text("$state　${agoText(c.lastSeenAt)}$count", style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    // 大按鈕或長按念說明時，用有文字的大顆按鈕；平常放右側圖示，一頁能看更多人
                    if (!selecting && labelled) Row(horizontalArrangement = Arrangement.spacedBy(gap())) {
                        KmButton("回覆", onReply, icon = "↩️", help = "不打開 LINE，直接回覆 $name")
                        KmButton("更多", onMore, icon = "⋯", tone = Tone.OUTLINE, help = "複製連結、改名、放到桌面、刪除")
                        if (onMove != null) { KmButton("▲", { onMove(-1) }, tone = Tone.OUTLINE, help = "往上移"); KmButton("▼", { onMove(1) }, tone = Tone.OUTLINE, help = "往下移") }
                    }
                }
                if (!s.compact && !labelled && !selecting) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(onReply, Modifier.semantics { contentDescription = "快速回覆 $name" }) { Text("↩️", style = MaterialTheme.typography.titleMedium) }
                    IconButton(onMore, Modifier.semantics { contentDescription = "$name 更多" }) { Text("⋯", style = MaterialTheme.typography.titleLarge) }
                }
            }
        }
    }
}

@Composable
private fun Count(n: Int) = Box(Modifier.background(KmRed, CircleShape).padding(6.dp, 1.dp)) {
    Text(if (n > 99) "99+" else "$n", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
}

/** 勾選多個之後的動作。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectionBar(vm: MainViewModel, home: HomeState, selected: Set<String>, go: (String) -> Unit) {
    var copy by remember { mutableStateOf(false) }; var move by remember { mutableStateOf(false) }; var remove by remember { mutableStateOf(false) }
    val chats: List<ChatEntity> = home.rows.orEmpty().map { it.chat }.filter { it.key in selected }
    val done = { vm.selected.value = emptySet() }
    Surface(tonalElevation = 4.dp) {
        FlowRow(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(gap()), verticalArrangement = Arrangement.spacedBy(gap())) {
            KmButton("複製連結", { copy = true }, icon = "🔗", tone = Tone.FILLED)
            KmButton("一次傳送", { go("broadcast") }, icon = "📣")
            KmButton("分組", { move = true }, icon = "📁")
            KmButton("釘選", { val on = chats.any { !it.pinned }; vm.editAll(selected) { it.copy(pinned = on) }; done() }, icon = "📌")
            KmButton(if (chats.all { it.archived }) "放回清單" else "收起來", { val on = chats.any { !it.archived }; vm.editAll(selected) { it.copy(archived = on) }; done() }, icon = "🗄")
            KmButton("刪除", { remove = true }, icon = "🗑", tone = Tone.DANGER)
            Spacer(Modifier.size(1.dp))
        }
    }
    if (copy) CopyDialog(chats, onClose = { copy = false }) { copy = false; done() }
    if (move) FolderDialog(vm, "", onClose = { move = false }) { f -> vm.editAll(selected) { it.copy(folder = f) }; move = false; done() }
    if (remove) ConfirmDialog("刪除 ${selected.size} 個聊天室？", "備註、分組、桌面捷徑會一起停用。刪除後幾秒內可以復原。", "刪除", { remove = false }) { vm.delete(selected); remove = false; done() }
}
