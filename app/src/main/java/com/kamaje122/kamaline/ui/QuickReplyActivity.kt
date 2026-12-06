package com.kamaje122.kamaline.ui

import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.ui.theme.KamaLineTheme

/** 快速回覆小視窗：透過 LINE 通知的 RemoteInput 送出文字。 */
class QuickReplyActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val key = intent.getStringExtra(EXTRA_KEY).orEmpty()
        setContent {
            KamaLineTheme {
                Surface {
                    ReplyDialog(key = key, onSend = { send(key, it) }, onClose = { finish() })
                }
            }
        }
    }

    /** @return 錯誤訊息；null 表示成功 */
    private fun send(key: String, text: String): String? {
        val action = ChatIntentCache.get(key)?.replyAction
            ?: return "這個聊天室目前沒有快速回覆入口，請等對方再傳一次訊息"
        return try {
            val inputs = action.remoteInputs ?: return "這則通知不支援快速回覆"
            val intent = Intent()
            val bundle = Bundle()
            inputs.forEach { bundle.putCharSequence(it.resultKey, text) }
            RemoteInput.addResultsToIntent(inputs, intent, bundle)
            action.actionIntent.send(this, 0, intent)
            Toast.makeText(applicationContext, "已送出", Toast.LENGTH_SHORT).show()
            finish()
            null
        } catch (e: Exception) {
            "送出失敗：${e.message ?: e.javaClass.simpleName}"
        }
    }

    companion object {
        private const val EXTRA_KEY = "key"
        fun intent(context: Context, key: String) =
            Intent(context, QuickReplyActivity::class.java)
                .putExtra(EXTRA_KEY, key)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

@Composable
private fun ReplyDialog(key: String, onSend: (String) -> String?, onClose: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var chat by remember { mutableStateOf<ChatEntity?>(null) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(key) { chat = context.km.repository.get(key) }

    Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("快速回覆 → ${chat?.shownName ?: "…"}", style = MaterialTheme.typography.titleMedium)
        chat?.lastPreview?.let {
            Text("最後訊息：$it", style = MaterialTheme.typography.bodyMedium, maxLines = 3)
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it; error = null },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("輸入要回覆的內容") },
            supportingText = {
                when {
                    error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
                    text.isBlank() -> Text("請先輸入內容")
                }
            },
            minLines = 2,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextButton(onClick = onClose) { Text("取消") }
            Button(enabled = text.isNotBlank(), onClick = { error = onSend(text.trim()) }) { Text("送出") }
        }
    }
}
