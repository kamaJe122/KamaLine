package com.kamaje122.kamaline.util

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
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

    fun listenerComponent(context: Context) =
        ComponentName(context, com.kamaje122.kamaline.service.LineListenerService::class.java)
}
