package com.kamaje122.kamaline.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

/** 分組與它的時段規則。時間用「當天第幾分鐘」，-1 = 不限。 */
data class FolderRule(
    val name: String,
    val color: Int = 0,
    val start: Int = -1,
    val end: Int = -1,
    /** 時段外：收起來（含緊急關鍵字的仍會顯示） */
    val hideOutside: Boolean = false,
    /** 時段內：整組排到最上面 */
    val topInside: Boolean = false,
    /** 時段內：只顯示這一組（交班、剪髮、上課時） */
    val soloInside: Boolean = false,
    val alert: Int = Alert.NONE,
    /** 整組自動收起的日期，0 = 沒有 */
    val endDate: Long = 0,
    /** 星期幾適用：第 0 位元是週一；0 = 每天 */
    val days: Int = 0,
    /** 整組不存訊息內容 */
    val noPreview: Boolean = false,
    /** 隔天沒有新訊息就整筆刪除（臨時客人） */
    val dropNextDay: Boolean = false,
) {
    val hasWindow: Boolean get() = start >= 0 || days != 0
}

/** 所有設定集中在這裡，設定頁一次列出。 */
data class AppSettings(
    // 紀錄
    val saveAvatars: Boolean = true,
    val storePreview: Boolean = true,
    val includeGroups: Boolean = true,
    val filterNonChat: Boolean = true,
    // 防止傳錯人
    val sameNameWarn: Boolean = true,
    val confirmOpen: Boolean = false,
    val speakOnOpen: Boolean = false,
    val confirmSend: Boolean = false,
    // 外觀
    val travelZone: String = "",
    val theme: Int = Theme.SYSTEM,
    val accent: Int = 0,
    val fontScale: Float = 1f,
    val compact: Boolean = false,
    val oneHand: Boolean = false,
    val bigButtons: Boolean = false,
    val haptics: Boolean = true,
    val speakHelp: Boolean = false,
    // 排序與整理
    val sort: Int = Sort.LATEST,
    val recentThree: Boolean = false,
    val folders: List<FolderRule> = emptyList(),
    val focusFolder: String = "",
    val staleDays: Int = 3,
    val autoArchiveDays: Int = 0,
    // 關鍵字
    val urgentAlert: Int = Alert.SPECIAL,
    val urgentWords: List<String> = emptyList(),
    val lowWords: List<String> = DEFAULT_LOW,
    // 回覆
    val templates: List<String> = DEFAULT_TEMPLATES,
    val emojis: String = "👍 🙏 😊 ❤️ 👌 🎉 😂 🙇",
    val nextAfterReply: Boolean = false,
    // 入口與提醒
    val keepEntries: Boolean = true,
    val dailyMode: Int = 0,
    val dailyAt: Int = 8 * 60,
    val quietStart: Int = -1,
    val quietEnd: Int = -1,
    // 隱私
    val pinHash: String = "",
    val biometric: Boolean = true,
    val lockAfterSec: Int = 60,
    val wipeAfterFails: Int = 0,
    val secureScreen: Boolean = false,
    val hidePreview: Boolean = false,
    val anonymous: Boolean = false,
    val clearPreviewDays: Int = 0,
    val deleteDays: Int = 0,
    // 桌面
    val launcherShortcuts: Boolean = true,
    val tileKey: String = "",
    /** 按快速設定磚直接送出的話；空白 = 打開聊天室 */
    val tileText: String = "",
    val bigSource: String = "",
    val bigCount: Int = 4,
    val bigKeepOn: Boolean = true,
    // 更新與進階
    val autoCheckUpdate: Boolean = true,
    val betaUpdates: Boolean = false,
    val automation: Boolean = false,
    val automationToken: String = "",
    val setupDone: Boolean = false,
    val job: String = "",
) {
    val locked: Boolean get() = pinHash.isNotEmpty()
    fun folder(name: String) = folders.firstOrNull { it.name == name }

    fun toJson(): JSONObject = JSONObject().apply {
        put("sameNameWarn", sameNameWarn)
        put("urgentAlert", urgentAlert)
        put("travelZone", travelZone)
        put("launcherShortcuts", launcherShortcuts)
        put("saveAvatars", saveAvatars)
        put("storePreview", storePreview); put("includeGroups", includeGroups); put("filterNonChat", filterNonChat)
        put("confirmOpen", confirmOpen); put("speakOnOpen", speakOnOpen); put("confirmSend", confirmSend)
        put("theme", theme); put("accent", accent); put("fontScale", fontScale.toDouble()); put("compact", compact)
        put("oneHand", oneHand); put("bigButtons", bigButtons); put("haptics", haptics); put("speakHelp", speakHelp)
        put("sort", sort); put("recentThree", recentThree); put("focusFolder", focusFolder)
        put("folders", JSONArray(folders.map {
            JSONObject().put("name", it.name).put("color", it.color).put("start", it.start).put("end", it.end)
                .put("hide", it.hideOutside).put("top", it.topInside).put("solo", it.soloInside).put("alert", it.alert).put("endDate", it.endDate).put("days", it.days).put("noPreview", it.noPreview).put("drop", it.dropNextDay)
        }))
        put("staleDays", staleDays); put("autoArchiveDays", autoArchiveDays)
        put("urgentWords", JSONArray(urgentWords)); put("lowWords", JSONArray(lowWords))
        put("templates", JSONArray(templates)); put("emojis", emojis); put("nextAfterReply", nextAfterReply)
        put("keepEntries", keepEntries); put("dailyMode", dailyMode); put("dailyAt", dailyAt)
        put("quietStart", quietStart); put("quietEnd", quietEnd)
        put("pinHash", pinHash); put("biometric", biometric); put("lockAfterSec", lockAfterSec); put("wipeAfterFails", wipeAfterFails)
        put("secureScreen", secureScreen); put("hidePreview", hidePreview); put("anonymous", anonymous)
        put("clearPreviewDays", clearPreviewDays); put("deleteDays", deleteDays)
        put("tileKey", tileKey); put("tileText", tileText); put("bigSource", bigSource); put("bigCount", bigCount); put("bigKeepOn", bigKeepOn)
        put("autoCheckUpdate", autoCheckUpdate); put("betaUpdates", betaUpdates)
        put("automation", automation); put("automationToken", automationToken); put("setupDone", setupDone); put("job", job)
    }

    companion object {
        val DEFAULT_LOW = listOf("收到", "謝謝", "謝謝老師", "早安", "好的", "OK", "貼圖", "傳送了貼圖")
        val DEFAULT_TEMPLATES = listOf("收到", "好的，謝謝", "我在忙，晚點回你", "約 {+10分} 到", "{時間} 回報：")

        fun fromJson(o: JSONObject): AppSettings {
            val d = AppSettings()
            fun list(k: String, def: List<String>) =
                o.optJSONArray(k)?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: def
            return AppSettings(
                sameNameWarn = o.optBoolean("sameNameWarn", d.sameNameWarn),
                urgentAlert = o.optInt("urgentAlert", d.urgentAlert),
                travelZone = o.optString("travelZone", d.travelZone),
                launcherShortcuts = o.optBoolean("launcherShortcuts", d.launcherShortcuts),
                saveAvatars = o.optBoolean("saveAvatars", d.saveAvatars),
                storePreview = o.optBoolean("storePreview", d.storePreview), includeGroups = o.optBoolean("includeGroups", d.includeGroups),
                filterNonChat = o.optBoolean("filterNonChat", d.filterNonChat), confirmOpen = o.optBoolean("confirmOpen"),
                speakOnOpen = o.optBoolean("speakOnOpen"), confirmSend = o.optBoolean("confirmSend"),
                theme = o.optInt("theme"), accent = o.optInt("accent"), fontScale = o.optDouble("fontScale", 1.0).toFloat().coerceIn(0.8f, 2f),
                compact = o.optBoolean("compact"), oneHand = o.optBoolean("oneHand"), bigButtons = o.optBoolean("bigButtons"),
                haptics = o.optBoolean("haptics", d.haptics), speakHelp = o.optBoolean("speakHelp"),
                sort = o.optInt("sort"), recentThree = o.optBoolean("recentThree"), focusFolder = o.optString("focusFolder"),
                folders = o.optJSONArray("folders")?.let { a ->
                    (0 until a.length()).map { a.getJSONObject(it) }.map {
                        FolderRule(
                            it.getString("name"), it.optInt("color"), it.optInt("start", -1), it.optInt("end", -1),
                            it.optBoolean("hide"), it.optBoolean("top"), it.optBoolean("solo"), it.optInt("alert"), it.optLong("endDate"), it.optInt("days"), it.optBoolean("noPreview"), it.optBoolean("drop"),
                        )
                    }
                } ?: emptyList(),
                staleDays = o.optInt("staleDays", d.staleDays), autoArchiveDays = o.optInt("autoArchiveDays"),
                urgentWords = list("urgentWords", d.urgentWords), lowWords = list("lowWords", d.lowWords),
                templates = list("templates", d.templates), emojis = o.optString("emojis", d.emojis), nextAfterReply = o.optBoolean("nextAfterReply"),
                keepEntries = o.optBoolean("keepEntries", d.keepEntries), dailyMode = o.optInt("dailyMode"), dailyAt = o.optInt("dailyAt", d.dailyAt),
                quietStart = o.optInt("quietStart", -1), quietEnd = o.optInt("quietEnd", -1),
                pinHash = o.optString("pinHash"), biometric = o.optBoolean("biometric", d.biometric),
                lockAfterSec = o.optInt("lockAfterSec", d.lockAfterSec), wipeAfterFails = o.optInt("wipeAfterFails"),
                secureScreen = o.optBoolean("secureScreen"), hidePreview = o.optBoolean("hidePreview"), anonymous = o.optBoolean("anonymous"),
                clearPreviewDays = o.optInt("clearPreviewDays"), deleteDays = o.optInt("deleteDays"),
                tileKey = o.optString("tileKey"), tileText = o.optString("tileText"), bigSource = o.optString("bigSource"), bigCount = o.optInt("bigCount", d.bigCount),
                bigKeepOn = o.optBoolean("bigKeepOn", d.bigKeepOn),
                autoCheckUpdate = o.optBoolean("autoCheckUpdate", d.autoCheckUpdate), betaUpdates = o.optBoolean("betaUpdates"),
                automation = o.optBoolean("automation"), automationToken = o.optString("automationToken"),
                setupDone = o.optBoolean("setupDone"), job = o.optString("job"),
            )
        }
    }
}

object Theme {
    const val SYSTEM = 0; const val LIGHT = 1; const val DARK = 2; const val CONTRAST = 3; const val RED = 4
    val labels = listOf("跟隨系統", "淺色", "深色", "高對比（大太陽下）", "夜間紅光")
}

object Sort {
    const val LATEST = 0; const val NAME = 1; const val DUE = 2; const val CUSTOM = 3
    val labels = listOf("最新訊息", "名稱", "預約日期", "自己排")
}

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("km_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AppSettings> = _state.asStateFlow()
    val current: AppSettings get() = _state.value

    private fun read(): AppSettings {
        prefs.getString(K_ALL, null)?.let { s -> runCatching { return AppSettings.fromJson(JSONObject(s)) } }
        // v1.0.2 以前的三個開關
        return AppSettings(
            storePreview = prefs.getBoolean("store_preview", true),
            includeGroups = prefs.getBoolean("include_groups", true),
            autoCheckUpdate = prefs.getBoolean("auto_check_update", true),
        )
    }

    @Synchronized
    fun update(change: (AppSettings) -> AppSettings) {
        val next = change(_state.value)
        prefs.edit().putString(K_ALL, next.toJson().toString()).apply()
        _state.value = next
    }

    private companion object { const val K_ALL = "all" }
}
