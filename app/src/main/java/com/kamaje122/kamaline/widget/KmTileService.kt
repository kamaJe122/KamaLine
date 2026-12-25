package com.kamaje122.kamaline.widget

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.kamaje122.kamaline.core.QuickSendReceiver
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.ui.BigButtonActivity
import com.kamaje122.kamaline.ui.OpenChatActivity
import com.kamaje122.kamaline.util.LinkBuilder
import kotlinx.coroutines.runBlocking

/** 下拉選單的快速設定磚：直達指定聊天室；沒指定就打開大按鈕模式。 */
class KmTileService : TileService() {
    private fun chat() = km.settings.current.tileKey.takeIf { it.isNotEmpty() }?.let { runBlocking { km.repository.get(it) } }

    override fun onStartListening() {
        val c = chat()
        qsTile?.apply {
            label = c?.let { km.nameOf(it) } ?: "KM 大按鈕"
            state = if (c != null && c.unread > 0) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            val say = km.settings.current.tileText
            if (Build.VERSION.SDK_INT >= 29) subtitle = when { c != null && say.isNotBlank() -> "送出：$say"; c != null && c.unread > 0 -> "${c.unread} 則新訊息"; else -> "KamaLine" }
            updateTile()
        }
    }

    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val c = chat(); val say = km.settings.current.tileText
        // 快速回報：不開畫面、不出聲，只跳一行小字告訴你送到了沒
        if (c != null && say.isNotBlank()) { unlockAndRun { QuickSendReceiver.sendAsync(this, c.key, say) }; return }
        val i = if (c == null) Intent(this, BigButtonActivity::class.java)
        else Intent(this, OpenChatActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse(LinkBuilder.openLink(c.key)))
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        unlockAndRun {
            if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 1, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            else @Suppress("DEPRECATION") startActivityAndCollapse(i)
        }
    }
}
