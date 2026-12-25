package com.kamaje122.kamaline.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.kamaje122.kamaline.R
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.core.Avatars
import com.kamaje122.kamaline.core.Notifier
import com.kamaje122.kamaline.core.QuickSendReceiver
import com.kamaje122.kamaline.core.Templates
import com.kamaje122.kamaline.data.AppSettings
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.data.ChatOrganizer
import com.kamaje122.kamaline.data.ChatRow
import com.kamaje122.kamaline.data.Sort
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.ui.common.timeText
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 小工具要放哪些聊天室：
 * `pinned` 釘選／`recent` 最新／`today` 今天的預約／`first` 清單第一位／`f:分組名`／`c:聊天室key`
 */
object WidgetSource {
    const val PINNED = "pinned"; const val RECENT = "recent"; const val TODAY = "today"; const val FIRST = "first"

    fun pick(source: String, rows: List<ChatRow>, max: Int): List<ChatRow> = when {
        source == RECENT -> rows.sortedByDescending { it.chat.sortTime }
        source == TODAY -> rows.filter { it.dueToday || it.birthday }.sortedBy { it.chat.dueAt }
        source == FIRST -> (rows.filter { it.dueToday && it.chat.dueAt > 0 }.sortedBy { it.chat.dueAt }.ifEmpty { rows }).take(1)
        source.startsWith("f:") -> rows.filter { it.chat.folder == source.drop(2) }
        source.startsWith("c:") -> rows.filter { it.chat.key == source.drop(2) }
        else -> rows.filter { it.chat.pinned }.ifEmpty { rows }
    }.take(max)

    fun label(source: String, name: (String) -> String?): String = when {
        source == RECENT -> "最新訊息"
        source == TODAY -> "今天的預約"
        source == FIRST -> "下一位"
        source.startsWith("f:") -> source.drop(2)
        source.startsWith("c:") -> name(source.drop(2)) ?: "聊天室"
        else -> "釘選"
    }

    fun rows(all: List<ChatEntity>, s: AppSettings): List<ChatRow> = ChatOrganizer.arrange(
        all, ChatIntentCache.availableKeys.value,
        s.copy(focusFolder = "", includeGroups = true, folders = s.folders.map { it.copy(hideOutside = false, soloInside = false) }, sort = if (s.sort == Sort.LATEST) Sort.LATEST else s.sort),
    )
}

/** 桌面小工具：可拉大縮小，一格一個聊天室。 */
class ChatWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = later(context) { ids.forEach { render(context, manager, it) } }
    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle?) = later(context) { render(context, manager, id) }
    override fun onDeleted(context: Context, ids: IntArray) { prefs(context).edit().apply { ids.forEach { remove("s$it"); remove("q$it") } }.apply() }

    private fun later(c: Context, block: suspend () -> Unit) {
        val done = goAsync()
        c.km.appScope.launch { try { block() } finally { done?.finish() } }
    }

    companion object {
        private fun prefs(c: Context) = c.getSharedPreferences("km_widgets", Context.MODE_PRIVATE)
        fun source(c: Context, id: Int) = prefs(c).getString("s$id", null) ?: WidgetSource.PINNED
        fun quick(c: Context, id: Int) = prefs(c).getString("q$id", "").orEmpty()
        fun save(c: Context, id: Int, source: String, quick: String) = prefs(c).edit().putString("s$id", source).putString("q$id", quick).commit()

        /** 新訊息、改尺寸、改設定可能同時要求重畫；一次畫一個，最後留下的一定是最新的。 */
        private val drawing = Mutex()
        suspend fun render(c: Context, mgr: AppWidgetManager, id: Int) = drawing.withLock { draw(c, mgr, id) }

        private suspend fun draw(c: Context, mgr: AppWidgetManager, id: Int) {
            val app = c.km; val s = app.settings.current
            val o = mgr.getAppWidgetOptions(id)
            val w = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 250); val h = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 180)
            val source = source(c, id); val quick = quick(c, id)
            val single = source.startsWith("c:") || source == WidgetSource.FIRST
            val header = !single && h >= 150
            val cols = if (single) 1 else (w / 78).coerceIn(1, 5)
            val lines = if (single) 1 else ((h - if (header) 34 else 0) / 84).coerceIn(1, 5)

            val v = RemoteViews(c.packageName, R.layout.widget_chats)
            v.removeAllViews(R.id.grid)
            val rows = WidgetSource.rows(app.repository.all(), s)
            val list = WidgetSource.pick(source, rows, cols * lines)
            val waiting = rows.count { it.chat.unread > 0 && !it.chat.archived }
            v.setViewVisibility(R.id.header, if (header) View.VISIBLE else View.GONE)
            v.setTextViewText(R.id.title, WidgetSource.label(source) { k -> rows.firstOrNull { it.chat.key == k }?.let { app.nameOf(it.chat, s) } })
            v.setTextViewText(R.id.count, if (waiting == 0) "沒有新訊息" else "$waiting 個聊天室有新訊息")
            v.setOnClickPendingIntent(R.id.header, Notifier.homeIntent(c, if (waiting > 0) "waiting" else ""))
            v.setViewVisibility(R.id.empty, if (list.isEmpty()) View.VISIBLE else View.GONE)
            v.setOnClickPendingIntent(R.id.empty, Notifier.homeIntent(c))

            list.chunked(cols).forEach { line ->
                val row = RemoteViews(c.packageName, R.layout.widget_row); row.removeAllViews(R.id.row)
                line.forEach { row.addView(R.id.row, tile(c, it, s)) }
                // 補空格，讓每一格一樣寬
                repeat(cols - line.size) { row.addView(R.id.row, RemoteViews(c.packageName, R.layout.widget_blank)) }
                v.addView(R.id.grid, row)
            }
            val one = list.firstOrNull()?.takeIf { single && quick.isNotEmpty() }
            v.setViewVisibility(R.id.quick, if (one != null) View.VISIBLE else View.GONE)
            if (one != null) {
                v.setTextViewText(R.id.quick, "➤ " + Templates.fill(quick, app.nameOf(one.chat, s)))
                v.setOnClickPendingIntent(R.id.quick, QuickSendReceiver.pending(c, one.chat.key, quick))
            }
            mgr.updateAppWidget(id, v)
        }

        private fun tile(c: Context, r: ChatRow, s: AppSettings): RemoteViews {
            val chat = r.chat; val name = c.km.nameOf(chat, s); val color = Avatars.colorOf(chat, r.folderColor)
            val t = RemoteViews(c.packageName, R.layout.widget_tile)
            t.setImageViewBitmap(R.id.icon, Avatars.badge(c, chat, name, color, useAvatar = !s.anonymous, size = 112))
            t.setTextViewText(R.id.name, name)
            t.setTextViewText(R.id.badge, if (chat.unread > 99) "99+" else chat.unread.toString())
            t.setViewVisibility(R.id.badge, if (chat.unread > 0) View.VISIBLE else View.GONE)
            val sub = when { chat.urgent -> "🔴 緊急"; r.dueToday -> timeText(chat.dueAt).substringAfter(' '); !r.available -> "等對方傳訊息"; else -> "" }
            t.setTextViewText(R.id.sub, sub); t.setViewVisibility(R.id.sub, if (sub.isEmpty()) View.GONE else View.VISIBLE)
            t.setContentDescription(R.id.tile, "打開 $name")
            t.setOnClickPendingIntent(R.id.tile, Notifier.openIntent(c, chat))
            return t
        }

        /** 請桌面直接加入一個小工具。 */
        fun requestPin(c: Context): Boolean {
            val m = AppWidgetManager.getInstance(c)
            return m.isRequestPinAppWidgetSupported && m.requestPinAppWidget(android.content.ComponentName(c, ChatWidget::class.java), null, null)
        }
    }
}
