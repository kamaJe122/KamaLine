package com.kamaje122.kamaline.widget

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.ui.common.KmButton
import com.kamaje122.kamaline.ui.common.LockGate
import com.kamaje122.kamaline.ui.common.Tone
import com.kamaje122.kamaline.ui.theme.KamaLineTheme
import com.kamaje122.kamaline.ui.theme.LocalKm
import kotlinx.coroutines.launch

/** 放小工具時選「裡面要放誰」。 */
class WidgetConfigActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(Activity.RESULT_CANCELED)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, 0)
        if (id == 0) { finish(); return }
        enableEdgeToEdge()
        setContent {
            KamaLineTheme {
                Surface(Modifier.fillMaxSize()) {
                    LockGate {
                        val s = LocalKm.current
                        val chats by km.repository.chats.collectAsState(emptyList())
                        var source by remember { mutableStateOf(ChatWidget.source(this@WidgetConfigActivity, id)) }
                        var quick by remember { mutableStateOf(ChatWidget.quick(this@WidgetConfigActivity, id)) }
                        val fixed = listOf(
                            WidgetSource.PINNED to "📌 釘選的聊天室", WidgetSource.RECENT to "🕐 最新訊息", WidgetSource.TODAY to "📅 今天的預約", WidgetSource.FIRST to "👉 下一位（一顆大按鈕）",
                        ) + s.folders.map { "f:${it.name}" to "📁 ${it.name}" }
                        Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("小工具要放誰？", style = MaterialTheme.typography.titleLarge)
                            Text("放好後可以按住拉大，格子會自動變多。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(fixed) { (k, label) -> KmButton(label, { source = k }, Modifier.fillMaxWidth(), tone = if (source == k) Tone.FILLED else Tone.OUTLINE) }
                                item { Text("或只放一個人：", Modifier.padding(top = 8.dp)) }
                                items(chats.filter { !it.archived }, key = { it.key }) { c ->
                                    KmButton(km.nameOf(c, s), { source = "c:${c.key}" }, Modifier.fillMaxWidth(), tone = if (source == "c:${c.key}") Tone.FILLED else Tone.OUTLINE)
                                }
                            }
                            if (source.startsWith("c:") || source == WidgetSource.FIRST)
                                OutlinedTextField(quick, { quick = it }, Modifier.fillMaxWidth(), label = { Text("加一顆快速回報鍵（可不填）") }, placeholder = { Text("例如：{時間} 到達現場") }, supportingText = { Text("按下去會直接送出，不出聲") })
                            KmButton("完成", {
                                ChatWidget.save(this@WidgetConfigActivity, id, source, quick.trim())
                                val app = km
                                app.appScope.launch { ChatWidget.render(app, AppWidgetManager.getInstance(app), id) }
                                setResult(Activity.RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)); finish()
                            }, Modifier.fillMaxWidth(), tone = Tone.FILLED)
                        }
                    }
                }
            }
        }
    }
}
