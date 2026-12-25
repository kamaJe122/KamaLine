package com.kamaje122.kamaline.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.kamaje122.kamaline.parser.LineNotificationParser

object PermissionUtil {

    /** 通知存取權（Notification Access）是否已開啟。 */
    fun hasNotificationAccess(context: Context): Boolean =
        NotificationManagerCompat.getEnabledListenerPackages(context).contains(context.packageName)

    fun notificationAccessIntent(): Intent =
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** LINE 有沒有安裝。 */
    fun isLineInstalled(context: Context): Boolean = try {
        context.packageManager.getPackageInfo(LineNotificationParser.LINE_PACKAGE, 0)
        true
    } catch (e: PackageManager.NameNotFoundException) {
        false
    }

    /** 是否允許安裝未知來源應用程式（程式內更新需要）。 */
    fun canInstallPackages(context: Context): Boolean =
        context.packageManager.canRequestPackageInstalls()

    fun installPermissionIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun canNotify(context: Context): Boolean = com.kamaje122.kamaline.core.Notifier.allowed(context)

    /** 省電功能會不會把 KamaLine 關掉。 */
    fun ignoresBattery(context: Context): Boolean =
        context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)

    fun batteryListIntent(): Intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** 應用程式資訊頁：解除「受限制的設定」和看耗電量都在這裡。 */
    fun appInfoIntent(context: Context): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** 直接跳到 KamaLine 的通知存取開關（Android 11 以上）。 */
    fun accessDetailIntent(context: Context): Intent = if (Build.VERSION.SDK_INT >= 30)
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS)
            .putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listenerComponent(context).flattenToString())
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    else notificationAccessIntent()

    fun appNotificationIntent(context: Context): Intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** 各品牌省電設定的位置。 */
    fun batteryGuide(brand: String = Build.MANUFACTURER): Pair<String, List<String>> = when (brand.lowercase()) {
        "samsung" -> "三星" to listOf("設定 → 電池 → 背景使用限制", "打開「永不進入休眠的應用程式」", "按右上角 ＋，加入 KM KamaLine")
        "xiaomi", "redmi", "poco" -> "小米／紅米／POCO" to listOf("長按 KamaLine 圖示 → 應用程式資訊", "打開「自動啟動」", "省電策略 → 選「無限制」", "最近使用畫面長按 KamaLine → 按鎖頭")
        "oppo", "realme", "oneplus" -> "OPPO／realme／一加" to listOf("設定 → 應用程式 → KM KamaLine → 電池用量", "打開「允許背景活動」和「允許自動啟動」", "最近使用畫面 → KamaLine 右上角 ⋮ → 鎖定")
        "vivo", "iqoo" -> "vivo" to listOf("設定 → 電池 → 背景耗電管理", "KM KamaLine → 選「允許背景高耗電」", "設定 → 應用程式 → 自動啟動 → 打開 KamaLine")
        "huawei", "honor" -> "華為／榮耀" to listOf("設定 → 應用程式 → 應用程式啟動管理", "把 KamaLine 的「自動管理」關掉", "三個開關（自動啟動、關聯啟動、背景活動）都打開")
        "asus" -> "華碩" to listOf("設定 → 電池 → 自動啟動管理", "打開 KM KamaLine", "電池最佳化 → 選「不最佳化」")
        "sony" -> "Sony" to listOf("設定 → 電池 → STAMINA 模式", "把 KamaLine 加入例外", "電池最佳化 → 選「不最佳化」")
        else -> "你的手機" to listOf("設定 → 應用程式 → KM KamaLine → 電池", "選「無限制」（或「不最佳化」）", "最近使用畫面把 KamaLine 鎖定")
    }

    fun listenerComponent(context: Context) =
        ComponentName(context, com.kamaje122.kamaline.service.LineListenerService::class.java)
}
