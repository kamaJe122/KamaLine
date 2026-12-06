package com.kamaje122.kamaline.ui.screens

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.kamaje122.kamaline.BuildConfig
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.ui.MainViewModel
import com.kamaje122.kamaline.update.UpdateState
import com.kamaje122.kamaline.util.PermissionUtil
import java.io.File

/** 更新區塊：檢查 → 下載 → 安裝，主畫面與設定頁共用。 */
@Composable
fun UpdateSection(vm: MainViewModel, state: UpdateState, compact: Boolean = false) {
    val context = LocalContext.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (!compact) Text("目前版本：v${BuildConfig.VERSION_NAME}（${BuildConfig.VERSION_CODE}）")
        when (state) {
            UpdateState.Idle -> if (!compact) OutlinedButton(onClick = { vm.checkUpdate() }) { Text("🔍 檢查更新") }
            UpdateState.Checking -> Text("檢查中…")
            UpdateState.UpToDate -> if (!compact) {
                Text("✅ 已是最新版")
                OutlinedButton(onClick = { vm.checkUpdate() }) { Text("🔍 再檢查一次") }
            }
            is UpdateState.Available -> {
                Text("🆕 有新版本 v${state.info.versionName}", style = MaterialTheme.typography.titleSmall)
                if (state.info.notes.isNotBlank() && !compact) {
                    Text(state.info.notes.take(400), style = MaterialTheme.typography.bodySmall)
                }
                Button(onClick = { vm.downloadUpdate(state.info) }) { Text("⬇️ 下載並安裝") }
            }
            is UpdateState.Downloading -> {
                Text("下載中 ${(state.progress * 100).toInt()}%")
                LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
            }
            is UpdateState.ReadyToInstall -> {
                Text("📦 v${state.info.versionName} 已下載完成")
                Button(onClick = { install(context, state.file) }) { Text("📲 安裝更新") }
                if (!PermissionUtil.canInstallPackages(context)) {
                    Text(
                        "第一次需允許「安裝不明應用程式（Install unknown apps）」，按下安裝會帶你去開啟。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            is UpdateState.Error -> {
                Text("⚠️ ${state.message}", color = MaterialTheme.colorScheme.error)
                if (!compact) OutlinedButton(onClick = { vm.checkUpdate() }) { Text("🔁 重試") }
            }
        }
    }
}

private fun install(context: Context, file: File) {
    if (!PermissionUtil.canInstallPackages(context)) {
        context.startActivity(PermissionUtil.installPermissionIntent(context))
    } else {
        context.km.updater.install(file)
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(top = 8.dp))
}
