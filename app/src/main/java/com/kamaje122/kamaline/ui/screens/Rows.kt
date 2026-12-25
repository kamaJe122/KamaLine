package com.kamaje122.kamaline.ui.screens

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kamaje122.kamaline.ui.common.KmButton
import com.kamaje122.kamaline.ui.common.Tone
import com.kamaje122.kamaline.ui.common.gap
import com.kamaje122.kamaline.ui.common.minuteText
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** 有標題與返回鍵的頁面骨架。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Page(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) = Scaffold(
    topBar = {
        TopAppBar(title = { Text(title, fontWeight = FontWeight.Bold) }, navigationIcon = { IconButton(onBack, Modifier.semantics { contentDescription = "返回" }) { Text("‹", style = MaterialTheme.typography.headlineMedium) } })
    },
) { pad ->
    Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp, 4.dp).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), content = content)
    }
}

/** 一塊相關設定。 */
@Composable
fun Block(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer) { Column(Modifier.fillMaxWidth().padding(16.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp), content = content) }
    }
}

@Composable
fun SwitchRow(title: String, hint: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().toggleable(on, role = Role.Switch, onValueChange = onChange).heightIn(min = 56.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (hint.isNotEmpty()) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(on, null)
    }
}

/** 顯示目前的值，按下去改。 */
@Composable
fun ValueRow(title: String, value: String, hint: String = "", onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 56.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (hint.isNotEmpty()) Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("$value ›", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Medium, modifier = Modifier.widthIn(max = 180.dp))
    }
}

@Composable
fun <T> ChoiceRow(title: String, options: List<Pair<T, String>>, value: T, hint: String = "", onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ValueRow(title, options.firstOrNull { it.first == value }?.second ?: "$value", hint) { open = true }
    if (open) AlertDialog(
        onDismissRequest = { open = false }, title = { Text(title) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (v, l) -> KmButton(l, { onPick(v); open = false }, Modifier.fillMaxWidth(), tone = if (v == value) Tone.FILLED else Tone.OUTLINE) }
            }
        },
        confirmButton = { TextButton(onClick = { open = false }) { Text("關閉") } },
    )
}

/** 編輯一串文字（範本、關鍵字），一行一個。 */
@Composable
fun ListRow(title: String, items: List<String>, hint: String, onSave: (List<String>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ValueRow(title, if (items.isEmpty()) "沒有" else "${items.size} 個", if (items.isEmpty()) hint else items.joinToString("、").take(60)) { open = true }
    if (open) {
        var t by remember { mutableStateOf(items.joinToString("\n")) }
        AlertDialog(
            onDismissRequest = { open = false }, title = { Text(title) },
            text = { Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Text("$hint\n一行一個。", style = MaterialTheme.typography.bodySmall); OutlinedTextField(t, { t = it }, Modifier.fillMaxWidth().heightIn(max = 320.dp), minLines = 5) } },
            confirmButton = { TextButton(onClick = { onSave(t.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct()); open = false }) { Text("儲存") } },
            dismissButton = { TextButton(onClick = { open = false }) { Text("取消") } },
        )
    }
}

fun pickTime(c: Context, minute: Int, onPick: (Int) -> Unit) = TimePickerDialog(c, { _, h, m -> onPick(h * 60 + m) }, (if (minute < 0) 480 else minute) / 60, (if (minute < 0) 0 else minute) % 60, true).show()

fun pickDate(c: Context, at: Long, onPick: (LocalDateTime) -> Unit) {
    val d = if (at > 0) Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()).toLocalDateTime() else LocalDateTime.now()
    DatePickerDialog(c, { _, y, m, day -> onPick(LocalDateTime.of(y, m + 1, day, d.hour, d.minute)) }, d.year, d.monthValue - 1, d.dayOfMonth).show()
}

fun LocalDateTime.ms(): Long = atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

/** 開始到結束的時段。 */
@Composable
fun WindowRow(title: String, start: Int, end: Int, hint: String, c: Context, none: String = "整天", onChange: (Int, Int) -> Unit) {
    ValueRow(title, if (start < 0 || end < 0) none else "${minuteText(start)}–${minuteText(end)}", hint) { pickTime(c, start) { a -> pickTime(c, if (end < 0) a else end) { b -> onChange(a, b) } } }
    if (start >= 0) Row(horizontalArrangement = Arrangement.spacedBy(gap())) { TextButton(onClick = { onChange(-1, -1) }) { Text("清除時段") } }
}
