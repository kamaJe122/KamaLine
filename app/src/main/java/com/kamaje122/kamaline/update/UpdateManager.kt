package com.kamaje122.kamaline.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.kamaje122.kamaline.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** 從 GitHub Releases 取得的最新版資訊。 */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val pageUrl: String,
)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val info: UpdateInfo) : UpdateState
    data class Downloading(val info: UpdateInfo, val progress: Float) : UpdateState
    data class ReadyToInstall(val info: UpdateInfo, val file: File) : UpdateState
    data class Error(val message: String) : UpdateState
}

/**
 * 程式內更新（In-app Update）：
 * 查詢 → 下載 APK → 交給系統安裝程式（Package Installer）。
 * Release 的 tag 格式為 v1.0.<versionCode>，CI 會自動建立。
 */
class UpdateManager(private val context: Context) {

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val apiUrl = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases/latest"

    suspend fun check(): UpdateState = withContext(Dispatchers.IO) {
        _state.value = UpdateState.Checking
        val result = try {
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "KM-KamaLine-Updater")
            }
            when (val code = conn.responseCode) {
                200 -> {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val info = parseRelease(body)
                    when {
                        info == null -> UpdateState.Error("最新版沒有 APK 檔案")
                        info.versionCode > BuildConfig.VERSION_CODE -> UpdateState.Available(info)
                        else -> UpdateState.UpToDate
                    }
                }
                404 -> UpdateState.Error("找不到發佈版本（repo 需為公開，且至少有一個 Release）")
                else -> UpdateState.Error("GitHub 回應 $code")
            }.also { conn.disconnect() }
        } catch (e: Exception) {
            UpdateState.Error("無法連線：${e.message ?: e.javaClass.simpleName}")
        }
        _state.value = result
        result
    }

    suspend fun download(info: UpdateInfo): UpdateState = withContext(Dispatchers.IO) {
        try {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val file = File(dir, "KM-KamaLine-${info.versionName}.apk")
            var conn = URL(info.apkUrl).openConnection() as HttpURLConnection
            conn.instanceFollowRedirects = true
            conn.setRequestProperty("User-Agent", "KM-KamaLine-Updater")
            // GitHub 下載會轉址到其他網域，手動跟隨以防跨協定
            var redirects = 0
            while (conn.responseCode in 300..399 && redirects < 5) {
                val next = conn.getHeaderField("Location")
                conn.disconnect()
                conn = URL(next).openConnection() as HttpURLConnection
                redirects++
            }
            if (conn.responseCode != 200) error("下載失敗（${conn.responseCode}）")
            val total = conn.contentLengthLong
            conn.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        if (total > 0) _state.value = UpdateState.Downloading(info, done.toFloat() / total)
                    }
                }
            }
            conn.disconnect()
            UpdateState.ReadyToInstall(info, file)
        } catch (e: Exception) {
            UpdateState.Error("下載失敗：${e.message ?: e.javaClass.simpleName}")
        }.also { _state.value = it }
    }

    fun markDownloading(info: UpdateInfo) {
        _state.value = UpdateState.Downloading(info, 0f)
    }

    /** 開啟系統安裝畫面。 */
    fun install(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    companion object {
        /** 解析 GitHub Release JSON；抽出來方便測試。 */
        fun parseRelease(json: String): UpdateInfo? {
            val obj = JSONObject(json)
            val tag = obj.optString("tag_name")
            val code = versionCodeFromTag(tag) ?: return null
            val assets = obj.optJSONArray("assets") ?: return null
            var apkUrl: String? = null
            for (i in 0 until assets.length()) {
                val a = assets.getJSONObject(i)
                if (a.optString("name").endsWith(".apk")) {
                    apkUrl = a.optString("browser_download_url")
                    break
                }
            }
            return UpdateInfo(
                versionCode = code,
                versionName = tag.removePrefix("v"),
                notes = obj.optString("body"),
                apkUrl = apkUrl ?: return null,
                pageUrl = obj.optString("html_url"),
            )
        }

        /** v1.0.12 → 12 */
        fun versionCodeFromTag(tag: String): Int? =
            tag.substringAfterLast('.').toIntOrNull()
    }
}
