package com.kamaje122.kamaline.ui.screens

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kamaje122.kamaline.R
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.ui.ChatLauncher
import com.kamaje122.kamaline.ui.ChatRow
import com.kamaje122.kamaline.ui.MainViewModel
import com.kamaje122.kamaline.ui.QuickReplyActivity
import com.kamaje122.kamaline.update.UpdateState
import com.kamaje122.kamaline.util.LinkBuilder
import com.kamaje122.kamaline.util.PermissionUtil
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(vm: MainViewModel, onOpenSettings: () -> Unit) {
    val context = LocalContext.current
    val rows by vm.rows.collectAsState()
    val query by vm.query.collectAsState()
    val update by vm.updateState.collectAsState()
    var hasAccess by remember { mutableStateOf(PermissionUtil.hasNotificationAccess(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasAccess = PermissionUtil.hasNotificationAccess(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("KM KamaLine") },
                actions = {
                    IconButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, "設定") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { StatusCard(hasAccess) { context.startActivity(PermissionUtil.notificationAccessIntent()) } }

            if (update is UpdateState.Available || update is UpdateState.Downloading || update is UpdateState.ReadyToInstall) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Box(Modifier.padding(16.dp)) { UpdateSection(vm, update, compact = true) }
                    }
                }
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { vm.query.value = it },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { vm.query.value = "" }) {
                            Icon(Icons.Default.Clear, "清除")
                        }
                    },
                    placeholder = { Text("搜尋聯絡人／群組") },
                )
            }

            if (rows.isEmpty()) {
                item {
                    Text(
                        if (query.isBlank()) "還沒有聊天室。\n開啟通知存取權後，請朋友傳一則 LINE，這裡就會出現。"
                        else "找不到「$query」",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(24.dp),
                    )
                }
            }
            items(rows, key = { it.chat.key }) { row -> ChatCard(row, vm) }
        }
    }
}

@Composable
private fun StatusCard(hasAccess: Boolean, onOpen: () -> Unit) {
    Card(
        Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = if (hasAccess) MaterialTheme.colorScheme.secondaryContainer
            else MaterialTheme.colorScheme.errorContainer
        ),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (hasAccess) "🟢 通知存取權已開啟" else "🔴 通知存取權尚未開啟",
                style = MaterialTheme.typography.titleMedium,
            )
            Text("Notification access", style = MaterialTheme.typography.bodySmall)
            Text("通知存取權", style = MaterialTheme.typography.bodySmall)
            Text("設定 → 通知 → 裝置與應用程式通知 → KM KamaLine", style = MaterialTheme.typography.bodySmall)
            if (!hasAccess) {
                Spacer(Modifier.padding(2.dp))
                Button(onClick = onOpen) { Text("前往開啟") }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun ChatCard(row: ChatRow, vm: MainViewModel) {
    val context = LocalContext.current
    val chat = row.chat
    var menu by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }

    Box {
        Card(
            Modifier.fillMaxWidth().combinedClickable(onClick = {}, onLongClick = { menu = true }),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (row.available) "🟢" else "🔴")
                    Spacer(Modifier.width(8.dp))
                    Text(
                        chat.shownName,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    if (chat.isGroup) AssistChip(onClick = {}, label = { Text("群組") })
                }
                chat.lastPreview?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    "${formatTime(chat.lastSeenAt)} · " + if (row.available) "入口可用" else "需等新訊息",
                    style = MaterialTheme.typography.bodySmall,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = {
                        copy(context, "KamaLine 連結", LinkBuilder.openLink(chat.key))
                    }) { Text("複製連結") }
                    FilledTonalButton(onClick = {
                        copy(context, "KamaLine 網頁連結", LinkBuilder.webLink(chat.key))
                    }) { Text("複製網頁連結") }
                    FilledTonalButton(onClick = {
                        (context as? Activity)?.let { ChatLauncher.open(it, chat.key) }
                    }) { Text("測試開啟") }
                    FilledTonalButton(onClick = {
                        context.startActivity(QuickReplyActivity.intent(context, chat.key))
                    }) { Text("快速回覆") }
                    FilledTonalButton(onClick = { pinShortcut(context, chat) }) { Text("建立桌面捷徑") }
                }
            }
        }
        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
            DropdownMenuItem(text = { Text("✏️ 重新命名顯示名稱") }, onClick = { menu = false; renaming = true })
            DropdownMenuItem(text = { Text("🗑️ 刪除") }, onClick = { menu = false; deleting = true })
        }
    }

    if (renaming) {
        var name by remember { mutableStateOf(chat.customName ?: chat.displayName) }
        AlertDialog(
            onDismissRequest = { renaming = false },
            title = { Text("重新命名") },
            text = {
                Column {
                    OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true)
                    Text("原始名稱：${chat.displayName}（留空則還原）", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { vm.rename(chat.key, name); renaming = false }) { Text("儲存") } },
            dismissButton = { TextButton(onClick = { renaming = false }) { Text("取消") } },
        )
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            title = { Text("刪除「${chat.shownName}」？") },
            text = { Text("刪除後，已貼到 Notion 的連結要等對方再傳訊息才會恢復。") },
            confirmButton = { TextButton(onClick = { vm.delete(chat.key); deleting = false }) { Text("刪除") } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text("取消") } },
        )
    }
}

private fun copy(context: Context, label: String, text: String) {
    val cm = context.getSystemService(ClipboardManager::class.java)
    cm.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, "已複製：$text", Toast.LENGTH_SHORT).show()
}

private fun pinShortcut(context: Context, chat: ChatEntity) {
    if (!ShortcutManagerCompat.isRequestPinShortcutSupported(context)) {
        Toast.makeText(context, "這支手機的桌面不支援捷徑", Toast.LENGTH_SHORT).show()
        return
    }
    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(LinkBuilder.openLink(chat.key)))
        .setPackage(context.packageName)
    val info = ShortcutInfoCompat.Builder(context, "chat_${chat.key}")
        .setShortLabel(chat.shownName.take(20))
        .setLongLabel("LINE：${chat.shownName}")
        .setIcon(IconCompat.createWithResource(context, R.mipmap.ic_launcher))
        .setIntent(intent)
        .build()
    ShortcutManagerCompat.requestPinShortcut(context, info, null)
}

private fun formatTime(ms: Long): String =
    SimpleDateFormat("MM/dd HH:mm", Locale.TAIWAN).format(Date(ms))
