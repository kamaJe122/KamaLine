package com.kamaje122.kamaline.ui.common

import android.content.Context
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.kamaje122.kamaline.core.AppLock
import com.kamaje122.kamaline.ui.theme.LocalKm
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 有設密碼時，內容前面先擋一道鎖；離開超過設定秒數就重新鎖上。 */
@Composable
fun LockGate(content: @Composable () -> Unit) {
    val s = LocalKm.current
    val owner = LocalLifecycleOwner.current
    val unlocked by AppLock.unlocked.collectAsStateWithLifecycle()
    DisposableEffect(owner, s.lockAfterSec) {
        val o = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP) AppLock.onLeave()
            if (e == Lifecycle.Event.ON_START) AppLock.onReturn(s.lockAfterSec)
        }
        owner.lifecycle.addObserver(o); onDispose { owner.lifecycle.removeObserver(o) }
    }
    SecureWindow()
    if (!s.locked || unlocked) content() else LockScreen()
}

fun hasBiometric(c: Context): Boolean = c.packageManager.run {
    hasSystemFeature(PackageManager.FEATURE_FINGERPRINT) || hasSystemFeature("android.hardware.biometrics.face")
}

private fun askBiometric(c: Context, signal: CancellationSignal) {
    val b = BiometricPrompt.Builder(c).setTitle("解鎖 KamaLine").setNegativeButton("用密碼", c.mainExecutor) { _, _ -> }
    if (Build.VERSION.SDK_INT >= 30) b.setAllowedAuthenticators(android.hardware.biometrics.BiometricManager.Authenticators.BIOMETRIC_STRONG)
    runCatching {
        b.build().authenticate(signal, c.mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = AppLock.success(c)
        })
    }
}

@Composable
private fun LockScreen() {
    val ctx = LocalContext.current; val s = LocalKm.current; val scope = rememberCoroutineScope()
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var wait by remember { mutableLongStateOf(AppLock.waitMs(ctx)) }
    LaunchedEffect(wait > 0) { while (wait > 0) { delay(1000); wait = AppLock.waitMs(ctx) } }
    if (s.biometric && hasBiometric(ctx)) DisposableEffect(Unit) {
        val signal = CancellationSignal(); askBiometric(ctx, signal); onDispose { signal.cancel() }
    }
    fun submit() {
        if (busy || pin.isEmpty()) return
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.Default) { AppLock.tryPin(ctx, pin) }
            busy = false; pin = ""
            if (!ok) {
                wait = AppLock.waitMs(ctx)
                val left = s.wipeAfterFails - AppLock.fails(ctx)
                error = "密碼不對" + if (s.wipeAfterFails > 0) "，再錯 $left 次就會清空資料" else ""
            }
        }
    }
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(Modifier.widthIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("🔒", style = MaterialTheme.typography.displayMedium)
                Text("KamaLine 已上鎖", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(
                    pin, { pin = it.filter(Char::isDigit).take(12); error = "" }, Modifier.fillMaxWidth(), label = { Text("密碼") }, singleLine = true,
                    enabled = wait <= 0, visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { submit() }), isError = error.isNotEmpty(),
                    supportingText = { Text(if (wait > 0) "錯太多次，請等 ${wait / 1000 + 1} 秒" else error) },
                )
                KmButton("解鎖", { submit() }, Modifier.fillMaxWidth(), tone = Tone.FILLED, enabled = !busy && pin.isNotEmpty() && wait <= 0)
                if (s.biometric && hasBiometric(ctx)) KmButton("用指紋或臉部解鎖", { askBiometric(ctx, CancellationSignal()) }, Modifier.fillMaxWidth(), icon = "👆")
            }
        }
    }
}
