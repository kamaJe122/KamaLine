package com.kamaje122.kamaline.core

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.service.quicksettings.TileService
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.kamaje122.kamaline.KamaLineApp
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.data.ChatOrganizer
import com.kamaje122.kamaline.ui.OpenChatActivity
import com.kamaje122.kamaline.util.LinkBuilder
import com.kamaje122.kamaline.widget.ChatWidget
import com.kamaje122.kamaline.widget.KmTileService
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** App 以外的畫面：桌面小工具、長按圖示的捷徑、釘選捷徑、快速設定磚。 */
class Surfaces(private val app: KamaLineApp) {
    private var job: Job? = null

    /** 短時間內多次變動只更新一次，省電。 */
    @Synchronized
    fun refresh() {
        if (job?.isActive == true) return
        job = app.appScope.launch { delay(1_200); refreshNow() }
    }

    suspend fun refreshNow() {
        runCatching {
            val mgr = AppWidgetManager.getInstance(app)
            mgr?.getAppWidgetIds(ComponentName(app, ChatWidget::class.java))?.forEach { ChatWidget.render(app, mgr, it) }
        }
        runCatching { updateDynamic() }
        runCatching { TileService.requestListeningState(app, ComponentName(app, KmTileService::class.java)) }
    }

    fun shortcut(chat: ChatEntity): ShortcutInfoCompat {
        val s = app.settings.current; val name = app.nameOf(chat, s)
        val color = Avatars.colorOf(chat, s.folder(chat.folder)?.color ?: 0)
        return ShortcutInfoCompat.Builder(app, id(chat.key)).setShortLabel(name.take(12)).setLongLabel(name.take(25))
            .setIcon(IconCompat.createWithBitmap(Avatars.badge(app, chat, name, color, useAvatar = !s.anonymous)))
            .setIntent(
                Intent(app, OpenChatActivity::class.java).setAction(Intent.ACTION_VIEW)
                    .setData(Uri.parse(LinkBuilder.openLink(chat.key))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ).build()
    }

    private suspend fun updateDynamic() {
        val s = app.settings.current
        val all = app.repository.all()
        // 已經釘在桌面的捷徑，名稱、顏色跟著更新
        val pinned = ShortcutManagerCompat.getShortcuts(app, ShortcutManagerCompat.FLAG_MATCH_PINNED).map { it.id }.toSet()
        all.filter { id(it.key) in pinned }.map { shortcut(it) }.takeIf { it.isNotEmpty() }?.let { ShortcutManagerCompat.updateShortcuts(app, it) }
        if (!s.launcherShortcuts || s.locked) { ShortcutManagerCompat.removeAllDynamicShortcuts(app); return }
        val top = ChatOrganizer.arrange(all, ChatIntentCache.availableKeys.value, s).take(4).map { shortcut(it.chat) }
        ShortcutManagerCompat.setDynamicShortcuts(app, top)
    }

    fun canPin() = ShortcutManagerCompat.isRequestPinShortcutSupported(app)
    fun pin(chat: ChatEntity): Boolean = ShortcutManagerCompat.requestPinShortcut(app, shortcut(chat), null)

    fun disableShortcut(key: String) {
        runCatching {
            ShortcutManagerCompat.disableShortcuts(app, listOf(id(key)), "這個聊天室已經從 KamaLine 刪除")
            ShortcutManagerCompat.removeDynamicShortcuts(app, listOf(id(key)))
        }
    }

    fun enableShortcut(chat: ChatEntity) { runCatching { ShortcutManagerCompat.enableShortcuts(app, listOf(shortcut(chat))) } }

    private fun id(key: String) = "chat_$key"
}
