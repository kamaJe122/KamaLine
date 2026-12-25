package com.kamaje122.kamaline.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kamaje122.kamaline.BuildConfig
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.ui.MainViewModel
import com.kamaje122.kamaline.ui.common.KmButton
import com.kamaje122.kamaline.ui.common.Tone
import com.kamaje122.kamaline.update.UpdateInfo
import com.kamaje122.kamaline.update.UpdateManager
import com.kamaje122.kamaline.update.UpdateState
import com.kamaje122.kamaline.util.PermissionUtil

/** 程式內更新（In-app Update）：檢查 → 下載並核對 → 安裝。 */
@Composable
fun UpdateCard(vm: MainViewModel) {
    val ctx = LocalContext.current
    val st by vm.updateState.collectAsStateWithLifecycle()
    var metered by remember { mutableStateOf<UpdateInfo?>(null) }
    Block("更新") {
        Text("目前版本 ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.titleMedium)
        when (val u = st) {
            UpdateState.Checking -> { Text("正在檢查…"); LinearProgressIndicator(Modifier.fillMaxWidth()) }
            UpdateState.UpToDate -> Text("✅ 已經是最新版")
            is UpdateState.Error -> Text("⚠️ ${u.message}", color = MaterialTheme.colorScheme.error)
            is UpdateState.Available -> {
                Text("🎁 有新版本 ${u.info.versionName}" + (if (u.info.beta) "（測試版）" else "") + "　${UpdateManager.sizeText(u.info.size)}", style = MaterialTheme.typography.titleMedium)
                if (u.info.notes.isNotBlank()) Text(u.info.notes)
                KmButton("下載並安裝", { if (ctx.km.updater.isMetered()) metered = u.info else vm.downloadUpdate(u.info) }, Modifier.fillMaxWidth(), icon = "⬇️", tone = Tone.FILLED)
            }
            is UpdateState.Downloading -> { Text("下載中 ${(u.progress * 100).toInt()}%"); LinearProgressIndicator({ u.progress }, Modifier.fillMaxWidth()) }
            is UpdateState.ReadyToInstall -> {
                Text(if (u.info.sha256.isNotEmpty()) "✅ 下載完成，檔案已核對" else "✅ 下載完成")
                if (!PermissionUtil.canInstallPackages(ctx)) KmButton("先允許安裝", { ctx.startActivity(PermissionUtil.installPermissionIntent(ctx)) }, Modifier.fillMaxWidth())
                KmButton("安裝", { ctx.km.updater.install(u.file) }, Modifier.fillMaxWidth(), tone = Tone.FILLED)
            }
            UpdateState.Idle -> Unit
        }
        if (st !is UpdateState.Checking && st !is UpdateState.Downloading) KmButton("檢查更新", { vm.checkUpdate() }, Modifier.fillMaxWidth(), icon = "🔄")
    }
    metered?.let { i ->
        ConfirmDialog("現在是行動網路", "更新檔約 ${UpdateManager.sizeText(i.size)}，會用掉你的上網流量。建議連上 Wi-Fi 再下載。", "還是要下載", { metered = null }) { metered = null; vm.downloadUpdate(i) }
    }
}
