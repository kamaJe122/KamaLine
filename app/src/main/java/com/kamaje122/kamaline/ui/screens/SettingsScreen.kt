package com.kamaje122.kamaline.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kamaje122.kamaline.BuildConfig
import com.kamaje122.kamaline.ui.MainViewModel
import com.kamaje122.kamaline.util.LinkBuilder
import com.kamaje122.kamaline.util.PermissionUtil

/**
 * 設定頁（後台）：最上方「功能總覽」一次看到所有功能與狀態，
 * 下面依「權限 → 紀錄 → 更新 → 資料 → 關於」分區。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: MainViewModel, onBack: () -> Unit) {
    val context = LocalContext.current
    val s by vm.settings.collectAsState()
    val update by vm.updateState.collectAsState()
    val totals by vm.totals.collectAsState()
    var hasAccess by remember { mutableStateOf(PermissionUtil.hasNotificationAccess(context)) }
    var canInstall by remember { mutableStateOf(PermissionUtil.canInstallPackages(context)) }
    val lineInstalled = remember { PermissionUtil.isLineInstalled(context) }
    var confirmClear by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        hasAccess = PermissionUtil.hasNotificationAccess(context)
        canInstall = PermissionUtil.canInstallPackages(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("設定與功能總覽") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // ── 0. 功能總覽 ──
            item {
                Section("📋 功能總覽") {
                    OverviewRow("🔔", "通知監聽", if (hasAccess) "🟢 已開啟" else "🔴 未開啟")
                    OverviewRow("💬", "LINE App", if (lineInstalled) "🟢 已安裝" else "🔴 未偵測到")
                    OverviewRow("🔗", "聊天室連結", "${totals.first} 個（🟢 ${totals.second} 可用）")
                    OverviewRow("✉️", "快速回覆", "依通知是否提供")
                    OverviewRow("📌", "桌面捷徑", "主畫面每列可建立")
                    OverviewRow("🌐", "Notion 網頁連結", "GitHub Pages 轉址")
                    OverviewRow("📝", "儲存訊息預覽", if (s.storePreview) "開" else "關")
                    OverviewRow("👥", "記錄範圍", if (s.includeGroups) "個人＋群組" else "只有個人")
                    OverviewRow("🔄", "自動檢查更新", if (s.autoCheckUpdate) "開" else "關")
                    OverviewRow("📲", "安裝更新權限", if (canInstall) "🟢 已允許" else "⚪ 尚未允許")
                    OverviewRow("🏷️", "版本", "v${BuildConfig.VERSION_NAME}")
                }
            }

            // ── 1. 權限 ──
            item {
                Section("🔐 權限") {
                    ActionRow(
                        "通知存取權（Notification access）",
                        "必要：用來讀取 LINE 通知裡的聊天室入口",
                        if (hasAccess) "已開啟" else "前往開啟",
                    ) { context.startActivity(PermissionUtil.notificationAccessIntent()) }
                    HorizontalDivider()
                    ActionRow(
                        "安裝不明應用程式（Install unknown apps）",
                        "程式內更新時需要",
                        if (canInstall) "已允許" else "前往允許",
                    ) { context.startActivity(PermissionUtil.installPermissionIntent(context)) }
                }
            }

            // ── 2. 紀錄設定 ──
            item {
                Section("💬 紀錄設定") {
                    SwitchRow("儲存訊息預覽", "關閉時會一併清除已存的預覽文字", s.storePreview, vm::setStorePreview)
                    HorizontalDivider()
                    SwitchRow("包含群組", "關閉＝只記錄個人聊天", s.includeGroups, vm::setIncludeGroups)
                }
            }

            // ── 3. 更新 ──
            item {
                Section("🔄 程式內更新") {
                    SwitchRow("開啟 App 時自動檢查", "向 GitHub Releases 查詢新版", s.autoCheckUpdate, vm::setAutoCheckUpdate)
                    HorizontalDivider()
                    UpdateSection(vm, update)
                }
            }

            // ── 4. 資料 ──
            item {
                Section("🗂️ 資料") {
                    Text("已記錄 ${totals.first} 個聊天室，入口可用 ${totals.second} 個")
                    OutlinedButton(onClick = { confirmClear = true }) {
                        Text("🧹 清除所有資料", color = MaterialTheme.colorScheme.error)
                    }
                }
            }

            // ── 5. 關於 ──
            item {
                Section("ℹ️ 關於") {
                    OverviewRow("", "App", "KM KamaLine")
                    OverviewRow("", "版本", "v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）")
                    OverviewRow("", "套件", BuildConfig.APPLICATION_ID)
                    OverviewRow("", "GitHub", BuildConfig.UPDATE_REPO)
                    OverviewRow("", "網頁轉址", LinkBuilder.WEB_BASE)
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("清除所有資料？") },
            text = { Text("會刪除所有聯絡人紀錄與記憶體中的入口，已貼出的連結需等新訊息才會恢復。設定值會保留。") },
            confirmButton = { TextButton(onClick = { vm.clearAll(); confirmClear = false }) { Text("清除") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("取消") } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun OverviewRow(icon: String, label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (icon.isNotEmpty()) Text(icon, modifier = Modifier.width(28.dp))
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SwitchRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(desc, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun ActionRow(title: String, desc: String, button: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(desc, style = MaterialTheme.typography.bodySmall)
        }
        TextButton(onClick = onClick) { Text(button) }
    }
}
