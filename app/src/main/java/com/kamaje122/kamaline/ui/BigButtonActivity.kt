package com.kamaje122.kamaline.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.core.Avatars
import com.kamaje122.kamaline.core.Speaker
import com.kamaje122.kamaline.data.ChatRow
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.ui.common.Avatar
import com.kamaje122.kamaline.ui.common.KeepScreenOn
import com.kamaje122.kamaline.ui.common.KmButton
import com.kamaje122.kamaline.ui.common.LockGate
import com.kamaje122.kamaline.ui.common.Tone
import com.kamaje122.kamaline.ui.screens.openChat
import com.kamaje122.kamaline.ui.theme.KamaLineTheme
import com.kamaje122.kamaline.ui.theme.LocalKm
import com.kamaje122.kamaline.widget.WidgetSource
import java.time.LocalTime

/** 大按鈕模式：畫面只有幾格大按鈕，給開車停等、廚房、平板工作台和長輩使用。 */
class BigButtonActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels { MainViewModel.factory(application) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { KamaLineTheme { Surface(Modifier.fillMaxSize()) { LockGate { Board() } } } }
    }

    @Composable
    private fun Board() {
        val s = LocalKm.current; val ctx = LocalContext.current
        val chats by vm.chats.collectAsStateWithLifecycle()
        val keys by ChatIntentCache.availableKeys.collectAsStateWithLifecycle()
        KeepScreenOn(s.bigKeepOn)
        // 晚上自動調暗，避免刺眼
        DisposableEffect(Unit) {
            val h = LocalTime.now().hour
            window.attributes = window.attributes.apply { screenBrightness = if (h >= 19 || h < 6) 0.25f else -1f }
            onDispose { }
        }
        val rows = keys.let { WidgetSource.pick(s.bigSource.ifEmpty { WidgetSource.PINNED }, WidgetSource.rows(chats, s), s.bigCount) }
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                KmButton("念最新訊息", {
                    val n = chats.filter { !it.archived }.maxByOrNull { it.lastSeenAt }
                    Speaker.say(ctx, if (n == null) "目前沒有訊息" else "${km.nameOf(n, s)} 說，${if (s.anonymous || s.hidePreview) "有新訊息" else n.lastPreview ?: "有新訊息"}")
                }, Modifier.weight(1f), icon = "🔊", tone = Tone.FILLED)
                KmButton("離開", { finish() }, icon = "✕", tone = Tone.OUTLINE)
            }
            if (rows.isEmpty()) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("還沒有聊天室。\n請先在主畫面釘選幾位。", textAlign = TextAlign.Center, style = MaterialTheme.typography.titleLarge) }
            else BoxWithConstraints(Modifier.fillMaxSize()) {
                val wide = maxWidth > maxHeight
                val cols = when { rows.size == 1 -> 1; wide && rows.size > 4 -> 3; else -> 2 }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    rows.chunked(cols).forEach { line ->
                        Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            line.forEach { r -> Cell(r, Modifier.weight(1f).fillMaxHeight()) }
                            repeat(cols - line.size) { Box(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Cell(r: ChatRow, modifier: Modifier) {
        val s = LocalKm.current; val c = r.chat
        val color = Color(Avatars.colorOf(c, r.folderColor)); val red = s.theme == com.kamaje122.kamaline.data.Theme.RED
        Box(modifier.clip(RoundedCornerShape(28.dp)).background(if (red) MaterialTheme.colorScheme.surfaceVariant else color.copy(alpha = if (r.available) .28f else .1f)).clickable { openChat(this, c.key) }.padding(8.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Avatar(c, 84.dp)
                Text(km.nameOf(c, s), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(if (!r.available) "請等對方傳訊息給你" else if (c.unread > 0) "🔴 ${c.unread} 則新訊息" else "", textAlign = TextAlign.Center)
            }
        }
    }
}
