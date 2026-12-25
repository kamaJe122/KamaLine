package com.kamaje122.kamaline.core

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Base64
import com.kamaje122.kamaline.km
import kotlinx.coroutines.flow.MutableStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** App 上鎖：密碼只存加鹽雜湊值，離開一段時間後自動鎖回去。 */
object AppLock {
    val unlocked = MutableStateFlow(false)
    private var leftAt = 0L

    fun hash(pin: String, salt: ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }): String {
        val h = derive(pin, salt)
        return Base64.encodeToString(salt, Base64.NO_WRAP) + ":" + Base64.encodeToString(h, Base64.NO_WRAP)
    }

    fun check(pin: String, stored: String): Boolean = runCatching {
        val (s, h) = stored.split(':')
        MessageDigest.isEqual(derive(pin, Base64.decode(s, Base64.NO_WRAP)), Base64.decode(h, Base64.NO_WRAP))
    }.getOrDefault(false)

    private fun derive(pin: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(pin.toCharArray(), salt, 60_000, 256)).encoded

    fun onLeave() { leftAt = SystemClock.elapsedRealtime() }
    fun onReturn(lockAfterSec: Int) {
        if (leftAt > 0 && SystemClock.elapsedRealtime() - leftAt >= lockAfterSec * 1000L) unlocked.value = false
        leftAt = 0
    }

    private fun prefs(c: Context): SharedPreferences = c.getSharedPreferences("km_lock", Context.MODE_PRIVATE)
    fun fails(c: Context) = prefs(c).getInt("fails", 0)
    /** 連錯越多次，等越久才能再試 */
    fun waitMs(c: Context): Long {
        val f = fails(c); if (f < 5) return 0
        val wait = minOf(30_000L shl minOf(f - 5, 5), 900_000L)
        return (prefs(c).getLong("at", 0) + wait - System.currentTimeMillis()).coerceIn(0, wait)
    }

    /** @return true 解鎖成功 */
    suspend fun tryPin(c: Context, pin: String): Boolean {
        val s = c.km.settings.current
        if (check(pin, s.pinHash)) { success(c); return true }
        val n = fails(c) + 1
        prefs(c).edit().putInt("fails", n).putLong("at", System.currentTimeMillis()).commit()
        if (s.wipeAfterFails > 0 && n >= s.wipeAfterFails) {
            c.km.clearAll(); prefs(c).edit().clear().commit()
        }
        return false
    }

    fun success(c: Context) { prefs(c).edit().clear().apply(); unlocked.value = true }
}
