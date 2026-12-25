package com.kamaje122.kamaline.ui.common

import android.app.Activity
import android.content.ClipData
import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.Build
import android.os.PersistableBundle
import android.view.HapticFeedbackConstants
import android.view.WindowManager
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.kamaje122.kamaline.core.Avatars
import com.kamaje122.kamaline.core.Speaker
import com.kamaje122.kamaline.data.ChatEntity
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.ui.theme.LocalKm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** 圓形頭像：外圈藍色是個人、綠色是群組；沒有頭像時顯示第一個字。 */
@Composable
fun Avatar(chat: ChatEntity, size: Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current; val s = LocalKm.current
    val name = ctx.km.nameOf(chat, s)
    val color = Color(Avatars.colorOf(chat, s.folder(chat.folder)?.color ?: 0))
    var pic by remember(chat.key) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(chat.key, s.anonymous, chat.lastSeenAt) {
        pic = if (s.anonymous) null else withContext(Dispatchers.IO) { Avatars.load(ctx, chat.key)?.asImageBitmap() }
    }
    val shape = if (chat.isGroup) RoundedCornerShape(size * 0.28f) else CircleShape
    Box(modifier.size(size).border(3.dp, if (chat.isGroup) Color(0xFF06C755) else Color(0xFF1E88E5), shape).padding(4.dp).clip(shape).background(color).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        pic?.let { Image(it, null, Modifier.size(size), contentScale = ContentScale.Crop) }
            ?: Text(Avatars.initial(name), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.42f).sp / LocalKm.current.fontScale)
    }
}

enum class Tone { FILLED, TONAL, OUTLINE, DANGER }

/** App 裡的按鈕：有震動回饋；打開「長按念說明」後，長按會說出用途。 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun KmButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, icon: String = "", help: String = text,
    tone: Tone = Tone.TONAL, enabled: Boolean = true,
) {
    val s = LocalKm.current; val view = LocalView.current; val ctx = LocalContext.current; val c = MaterialTheme.colorScheme
    val (bg, fg) = when (tone) {
        Tone.FILLED -> c.primary to c.onPrimary
        Tone.TONAL -> c.secondaryContainer to c.onSecondaryContainer
        Tone.OUTLINE -> Color.Transparent to c.onSurface
        Tone.DANGER -> Color.Transparent to c.error
    }
    val shape = RoundedCornerShape(16.dp)
    val outlined = tone == Tone.OUTLINE || tone == Tone.DANGER
    Box(
        modifier.clip(shape).background(if (enabled) bg else c.onSurface.copy(alpha = .08f))
            .then(if (outlined) Modifier.border(1.dp, if (tone == Tone.DANGER) c.error else c.outline, shape) else Modifier)
            .combinedClickable(
                enabled = enabled, role = Role.Button,
                onLongClickLabel = if (s.speakHelp) "念出說明" else null,
                onLongClick = if (s.speakHelp) ({ Speaker.say(ctx, help) }) else null,
                onClick = { if (s.haptics) view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); onClick() },
            )
            .heightIn(min = if (s.bigButtons) 64.dp else 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            (if (icon.isEmpty()) "" else "$icon ") + text, color = if (enabled) fg else c.onSurface.copy(alpha = .4f), textAlign = TextAlign.Center,
            style = if (s.bigButtons) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge,
        )
    }
}

/** 小標籤：狀態、分組、預約日期… */
@Composable
fun Pill(text: String, color: Color, modifier: Modifier = Modifier) {
    val red = LocalKm.current.theme == com.kamaje122.kamaline.data.Theme.RED
    val tint = if (red) MaterialTheme.colorScheme.primary else color
    Surface(modifier, shape = RoundedCornerShape(8.dp), color = tint.copy(alpha = .16f)) {
        Text(text, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
fun gap(): Dp = if (LocalKm.current.bigButtons) 14.dp else 8.dp

fun agoText(ms: Long, now: Long = System.currentTimeMillis()): String {
    if (ms <= 0) return "還沒有"
    val m = (now - ms) / 60_000
    return when {
        m < 1 -> "剛剛"; m < 60 -> "$m 分鐘前"; m < 24 * 60 -> "${m / 60} 小時前"
        else -> { val d = ChronoUnit.DAYS.between(dateOf(ms), dateOf(now)); if (d <= 1) "昨天" else "$d 天前" }
    }
}

private fun dateOf(ms: Long): LocalDate = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
fun timeText(ms: Long, zone: ZoneId = ZoneId.systemDefault()): String = Instant.ofEpochMilli(ms).atZone(zone).format(DateTimeFormatter.ofPattern("M/d HH:mm"))
fun dueText(ms: Long): String = if (ms <= 0) "" else "📅 " + timeText(ms)
fun minuteText(m: Int): String = if (m < 0) "不限" else "%02d:%02d".format(m / 60, m % 60)

object Clip {
    /** 複製文字；[html] 給 Notion／試算表貼上時變成可點的連結。 */
    fun copy(c: Context, text: String, toast: String, html: String? = null, sensitive: Boolean = false) {
        val data = if (html == null) ClipData.newPlainText("KamaLine", text) else ClipData.newHtmlText("KamaLine", text, html)
        if (sensitive && Build.VERSION.SDK_INT >= 33) data.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
        c.getSystemService(ClipboardManager::class.java).setPrimaryClip(data)
        Toast.makeText(c.applicationContext, toast, Toast.LENGTH_SHORT).show()
    }

    fun share(c: Context, text: String, title: String = "分享連結") {
        c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), title))
    }
}

fun qrBitmap(text: String, size: Int = 720): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, mapOf(EncodeHintType.MARGIN to 2))
    val px = IntArray(m.width * m.height) { if (m.get(it % m.width, it / m.width)) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
    return Bitmap.createBitmap(px, m.width, m.height, Bitmap.Config.ARGB_8888)
}

/** 依設定禁止截圖。 */
@Composable
fun SecureWindow() {
    val s = LocalKm.current; val act = LocalContext.current as? Activity
    DisposableEffect(s.secureScreen) {
        if (s.secureScreen) act?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE) else act?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { }
    }
}

@Composable
fun KeepScreenOn(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(on) { view.keepScreenOn = on; onDispose { view.keepScreenOn = false } }
}

/** 手機畫面示意圖：安裝教學用，圈起來的地方就是要按的位置。 */
@Composable
fun PhoneSketch(title: String, rows: List<SketchRow>, modifier: Modifier = Modifier, menu: Boolean = false, popup: String? = null) {
    val c = MaterialTheme.colorScheme
    Surface(modifier.widthIn(max = 300.dp).fillMaxWidth().border(3.dp, c.outline, RoundedCornerShape(24.dp)).clearAndSetSemantics { }, shape = RoundedCornerShape(24.dp), color = c.surface) {
        Box {
            Column(Modifier.padding(PaddingValues(16.dp, 18.dp)), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("‹  $title", Modifier.weight(1f), fontWeight = FontWeight.Bold)
                    if (menu) Ring { Text(" ⋮ ", fontWeight = FontWeight.Black) }
                }
                rows.forEach { r ->
                    val line: @Composable () -> Unit = {
                        Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(r.text, Modifier.weight(1f), color = if (r.dim) c.onSurface.copy(alpha = .38f) else c.onSurface)
                            r.on?.let { on ->
                                Box(Modifier.size(38.dp, 22.dp).clip(CircleShape).background(if (on) Color(0xFF06C755) else c.outline.copy(alpha = if (r.dim) .3f else .6f)).padding(3.dp), contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart) {
                                    Box(Modifier.size(16.dp).background(Color.White, CircleShape))
                                }
                            }
                        }
                    }
                    if (r.ring) Ring(line) else line()
                }
            }
            if (popup != null) Surface(Modifier.align(Alignment.TopEnd).padding(top = 48.dp, end = 12.dp), shape = RoundedCornerShape(10.dp), shadowElevation = 8.dp, color = c.surfaceContainerHigh) {
                Box(Modifier.padding(6.dp)) { Ring { Text(popup, Modifier.padding(8.dp)) } }
            }
        }
    }
}

data class SketchRow(val text: String, val on: Boolean? = null, val dim: Boolean = false, val ring: Boolean = false)

@Composable
private fun Ring(content: @Composable () -> Unit) =
    Box(Modifier.border(3.dp, Color(0xFFE53935), RoundedCornerShape(14.dp)).padding(2.dp)) { content() }
