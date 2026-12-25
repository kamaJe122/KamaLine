package com.kamaje122.kamaline.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.content.FileProvider
import com.kamaje122.kamaline.BuildConfig
import android.net.ConnectivityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import java.security.MessageDigest
import javax.net.ssl.SSLException

/** 從 GitHub Releases 取得的最新版資訊。 */
data class UpdateInfo(
    val versionCode: Int,
    val versionName: String,
    val notes: String,
    val apkUrl: String,
    val pageUrl: String,
    /** GitHub 提供的 APK 大小（位元組）與 SHA-256，安裝前核對用 */
    val size: Long = 0,
    val sha256: String = "",
    val beta: Boolean = false,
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

    private val apiUrl = "https://api.github.com/repos/${BuildConfig.UPDATE_REPO}/releases"

    /** 目前的網路要不要算錢（行動網路）。 */
    fun isMetered(): Boolean =
        context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered ?: false

    suspend fun check(beta: Boolean = false): UpdateState = withContext(Dispatchers.IO) {
        _state.value = UpdateState.Checking
        val result = try {
            val conn = (URL(if (beta) "$apiUrl?per_page=15" else "$apiUrl/latest").openConnection() as HttpURLConnection).apply {
                connectTimeout = 10_000
                readTimeout = 10_000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "KM-KamaLine-Updater")
            }
            when (val code = conn.responseCode) {
                200 -> {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    val info = if (beta) parseNewest(body) else parseRelease(body)
                    when {
                        info == null -> UpdateState.Error("最新版沒有 APK 檔案")
                        info.versionCode > BuildConfig.VERSION_CODE -> UpdateState.Available(info)
                        else -> UpdateState.UpToDate
                    }
                }
                404 -> UpdateState.Error("找不到發佈版本（repo 需為公開，且至少有一個 Release）")
                403, 429 -> UpdateState.Error("查詢太頻繁，請一小時後再試")
                else -> UpdateState.Error("更新伺服器暫時沒有回應（$code）")
            }.also { conn.disconnect() }
        } catch (e: Exception) {
            UpdateState.Error(networkError(e))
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
            val digest = MessageDigest.getInstance("SHA-256")
            conn.inputStream.use { input ->
                file.outputStream().use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        digest.update(buf, 0, n)
                        done += n
                        if (total > 0) _state.value = UpdateState.Downloading(info, done.toFloat() / total)
                    }
                }
            }
            conn.disconnect()
            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (info.sha256.isNotEmpty() && !info.sha256.equals(actual, ignoreCase = true)) error("檔案核對不符，已刪除。請稍後再試一次")
            UpdateState.ReadyToInstall(info, file)
        } catch (e: Exception) {
            File(context.cacheDir, "updates").listFiles()?.forEach { it.delete() }
            UpdateState.Error(if (e is IllegalStateException) e.message!! else "下載中斷。${networkError(e)}")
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

    /** 這支 App 的簽章指紋（SHA-256），可以和 README 上的對照。 */
    @Suppress("DEPRECATION")
    fun signature(): String = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
        val cert = info.signingInfo!!.apkContentsSigners.first().toByteArray()
        MessageDigest.getInstance("SHA-256").digest(cert).joinToString(":") { "%02X".format(it) }
    }.getOrDefault("讀不到")

    companion object {
        /** 解析 GitHub Release JSON；抽出來方便測試。 */
        fun parseRelease(json: String): UpdateInfo? {
            return parseRelease(JSONObject(json))
        }

        /** 測試版頻道：含預先發佈，取版本號最大的。 */
        fun parseNewest(json: String): UpdateInfo? {
            val a = JSONArray(json)
            return (0 until a.length()).map { a.getJSONObject(it) }.filter { !it.optBoolean("draft") }
                .mapNotNull { parseRelease(it) }.maxByOrNull { it.versionCode }
        }

        private fun parseRelease(obj: JSONObject): UpdateInfo? {
            val tag = obj.optString("tag_name")
            val code = versionCodeFromTag(tag) ?: return null
            val assets = obj.optJSONArray("assets") ?: return null
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.optString("name").endsWith(".apk") } ?: return null
            return UpdateInfo(
                versionCode = code,
                versionName = tag.removePrefix("v"),
                notes = cleanNotes(obj.optString("body")),
                apkUrl = apk.optString("browser_download_url"),
                pageUrl = obj.optString("html_url"),
                size = apk.optLong("size"),
                sha256 = apk.optString("digest").removePrefix("sha256:").takeIf { it.length == 64 }.orEmpty(),
                beta = obj.optBoolean("prerelease"),
            )
        }

        private val TRAILER = Regex("^[A-Za-z][A-Za-z-]*(-By|-Session|-Id): ", RegexOption.IGNORE_CASE)

        /** 只留給使用者看的說明：去掉提交署名、內部連結和產生器標記。 */
        fun cleanNotes(raw: String): String = raw.lineSequence().map { it.trimEnd() }
            .filterNot { TRAILER.containsMatchIn(it.trim()) || "Generated with" in it || "claude.ai/" in it || "手機下載下方 APK" in it }
            .joinToString("\n") { it.removePrefix("自動建置：").trimStart('#', ' ') }
            .replace(Regex("\n{3,}"), "\n\n").trim()

        /** 網路錯誤換成看得懂的中文。 */
        fun networkError(e: Throwable): String = when (e) {
            is UnknownHostException, is ConnectException, is NoRouteToHostException -> "目前沒有網路，請連上網路後再試"
            is SocketTimeoutException -> "網路太慢，等太久了，請稍後再試"
            is SSLException -> "無法安全連線，請檢查手機的日期時間是否正確"
            else -> "暫時連不上，請稍後再試"
        }

        fun sizeText(bytes: Long): String = if (bytes <= 0) "大小未知" else "%.1f MB".format(bytes / 1_048_576.0)

        /** v1.0.12 → 12 */
        fun versionCodeFromTag(tag: String): Int? =
            tag.substringAfterLast('.').toIntOrNull()
    }
}
