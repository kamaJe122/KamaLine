package com.kamaje122.kamaline.ui

import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import com.kamaje122.kamaline.cache.CachedChat
import com.kamaje122.kamaline.cache.ChatIntentCache
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.service.LineListenerService
import com.kamaje122.kamaline.ui.common.Avatar
import com.kamaje122.kamaline.ui.common.LockGate
import com.kamaje122.kamaline.ui.common.agoText
import com.kamaje122.kamaline.ui.common.dueText
import com.kamaje122.kamaline.ui.theme.KamaLineTheme
import com.kamaje122.kamaline.util.LinkBuilder
import com.kamaje122.kamaline.util.PermissionUtil
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 跳板（Trampoline Activity）：處理 kamaline://open 與 kamaline://reply。
 * 有入口就直接開；沒入口、同名或需要確認時，留在 KamaLine 問清楚，不會亂跳到別人的聊天室。
 */
class OpenChatActivity : ComponentActivity() {
    private sealed interface Step {
        data object Waiting : Step
        data object Confirm : Step
        data class Choose(val list: List<CachedChat>) : Step
        data object Failed : Step
    }

    private var step by mutableStateOf<Step?>(null)
    private var key = ""
    private var chat: ChatEntity? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = LinkBuilder.parse(intent?.data)
        if (target == null) {
            Toast.makeText(applicationContext, "連結格式不正確，請回 KamaLine 重新複製", Toast.LENGTH_LONG).show()
            finish(); return
        }
        key = km.repository.resolve(target.code)
        if (target.reply) {
            startActivity(QuickReplyActivity.intent(this, key, target.text)); finish(); return
        }
        // 資料庫只查一筆，幾毫秒內完成；先知道是誰，才能判斷要不要確認
        chat = runBlocking { km.repository.get(key) }
        if (ChatIntentCache.candidates(key).isEmpty() && !LineListenerService.connected.value && PermissionUtil.hasNotificationAccess(this)) waitForEntry()
        else decide()
    }

    /** 唯一決定「直接開、先問、還是不能開」的地方。 */
    private fun decide() {
        val s = km.settings.current
        val options = ChatIntentCache.candidates(key)
        when {
            options.isEmpty() -> show(Step.Failed)
            s.sameNameWarn && (chat?.needsChoice == true || options.size > 1 && chat?.samePerson != true) -> show(Step.Choose(options))
            s.confirmOpen || chat?.confirmOpen == true -> show(Step.Confirm)
            else -> launchChat()
        }
    }

    private fun launchChat(chosen: CachedChat? = null) {
        if (ChatLauncher.send(this, key, chat, chosen)) finish() else show(Step.Failed)
    }

    /** 剛開機或剛被喚醒時，監聽服務可能還沒接上，等一下再判斷。 */
    private fun waitForEntry() {
        show(Step.Waiting)
        lifecycleScope.launch {
            withTimeoutOrNull(3_500) { ChatIntentCache.availableKeys.first { key in it } }
            // 等待期間資料可能更新了（例如發現同名），重新讀一次再決定
            delay(200); chat = km.repository.get(key)
            decide()
        }
    }

    private fun show(next: Step) {
        val first = step == null
        step = next
        if (first) setContent { KamaLineTheme { LockGate { Sheet() } } }
    }

    @Composable
    private fun Sheet() {
        val outside = remember { MutableInteractionSource() }
        Box(
            Modifier.fillMaxSize().background(Color.Black.copy(alpha = .5f)).clickable(outside, null) { finish() }.safeDrawingPadding().padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(Modifier.widthIn(max = 460.dp).fillMaxWidth().clickable(outside, null) {}, shape = RoundedCornerShape(28.dp), tonalElevation = 6.dp) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    val s = km.settings.current
                    val name = chat?.let { km.nameOf(it, s) }
                    chat?.let { Avatar(it, 72.dp) }
                    when (val st = step) {
                        Step.Waiting -> { CircularProgressIndicator(Modifier.size(36.dp)); Text("正在找 ${name ?: "這個聊天室"}…") }
                        Step.Confirm -> {
                            Text("要打開這位嗎？", style = MaterialTheme.typography.titleMedium)
                            Who(name)
                            Big("打開") { launchChat() }
                            TextButton(onClick = { finish() }) { Text("不是，取消") }
                        }
                        is Step.Choose -> {
                            Text("有 ${st.list.size.coerceAtLeast(2)} 個人都叫「$name」", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                            Text("LINE 沒有提供分辨方法，請看訊息內容選對的那位。", textAlign = TextAlign.Center)
                            st.list.forEach { c ->
                                OutlinedCard(onClick = { launchChat(c) }, modifier = Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(14.dp)) {
                                        Text(if (s.hidePreview) "（訊息已隱藏）" else c.preview ?: "（沒有存訊息）")
                                        Text(agoText(c.updatedAt), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                            TextButton(onClick = {
                                val app = km
                                app.appScope.launch { app.repository.edit(key) { it.copy(samePerson = true) } }
                                ChatIntentCache.collapse(key); launchChat()
                            }) { Text("都是同一個人，以後不用再問") }
                        }
                        else -> {
                            Text(if (name == null) "KamaLine 還不認識這個聊天室" else "現在還不能直接打開「$name」", style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                            val access = PermissionUtil.hasNotificationAccess(this@OpenChatActivity)
                            Text(
                                when {
                                    !access -> "KamaLine 還沒有看通知的權限，請先完成設定。"
                                    name == null -> "可能已經刪除，或是在另一支手機建立的。請對方傳一次 LINE 訊息給你就會出現。"
                                    else -> "請等對方再傳一次 LINE 訊息給你，就可以打開了。\n為了避免傳錯人，KamaLine 不會自動跳到 LINE。"
                                },
                                textAlign = TextAlign.Center,
                            )
                            if (!access) Big("去完成設定") { startActivity(Intent(this@OpenChatActivity, MainActivity::class.java).putExtra(MainActivity.EXTRA_FILTER, "setup")); finish() }
                            chat?.phone?.takeIf { it.isNotBlank() }?.let { p -> Big("📞 打電話給他") { ChatLauncher.dial(this@OpenChatActivity, p); finish() } }
                            OutlinedButton(onClick = { ChatLauncher.openLineHome(this@OpenChatActivity); finish() }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text("打開 LINE 首頁，我自己找") }
                            Row {
                                TextButton(onClick = { startActivity(Intent(this@OpenChatActivity, MainActivity::class.java)); finish() }) { Text("回 KamaLine") }
                                TextButton(onClick = { finish() }) { Text("關閉") }
                            }
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Who(name: String?) {
        val c = chat ?: return
        Text(name.orEmpty(), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        val info = listOfNotNull(
            if (c.isGroup) "👥 群組" else "👤 個人", c.folder.ifEmpty { null }, c.tagList.joinToString("、").ifEmpty { null }, dueText(c.dueAt).ifEmpty { null },
        ).joinToString("　")
        Text(info, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (c.note.isNotBlank()) Text(c.note, textAlign = TextAlign.Center)
    }

    @Composable
    private fun Big(text: String, onClick: () -> Unit) =
        Button(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(text, style = MaterialTheme.typography.titleMedium) }
}
