package com.kamaje122.kamaline.maps

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Looper
import android.os.SystemClock
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.coroutines.resume

/** 用使用者自己的金鑰問 Google 地圖要開多久。只在使用者按「查車程」時才連網 */
class GoogleMaps(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("google_maps", Context.MODE_PRIVATE)
    /** 不跟備份檔走，也不會出現在設定的匯出裡 */
    private val keyFile = File(app.noBackupFilesDir, "google_maps_key")

    var key: String
        get() = runCatching { keyFile.readText() }.getOrDefault("")
        set(v) {
            val clean = v.filterNot { it.isWhitespace() }
            if (clean.isEmpty()) keyFile.delete() else keyFile.writeText(clean)
        }
    val isReady get() = key.isNotEmpty()

    /** 上次從哪裡出發（[HERE] 或地址） */
    var from: String
        get() = prefs.getString("from", HERE) ?: HERE
        set(v) = prefs.edit().putString("from", v.trim()).apply()
    var mode: TravelMode
        get() = TravelMode.of(prefs.getString("mode", null))
        set(v) = prefs.edit().putString("mode", v.key).apply()

    /** 今天用這支手機查了幾次 */
    val askedToday get() = if (prefs.getLong("day", 0) == LocalDate.now().toEpochDay()) prefs.getInt("count", 0) else 0
    val usage get() = if (isReady) "今天查了 $askedToday 次（免費金鑰一天 $FREE_PER_DAY 次）" else ""

    /** 現在出發要多久。@throws MapsMcp.Failure */
    fun way(from: String, to: String, mode: TravelMode): MapsMcp.Way {
        val q = MapsMcp.wayQuestion(from, to, mode)
        // 只寫店名沒寫縣市時：從現在的位置附近找，不然先當作台灣的
        val near = q.getJSONObject("origin").optJSONObject("latLng")
        when {
            near != null -> q.put("locationBias", near)
            ZoneId.systemDefault().id == "Asia/Taipei" -> q.put("locationBias", JSONObject().put("latitude", 24.15).put("longitude", 120.95))
        }
        synchronized(GoogleMaps) { prefs.edit().putInt("count", askedToday + 1).putLong("day", LocalDate.now().toEpochDay()).apply() }
        return MapsMcp.way(MapsMcp.call(key, "compute_routes", q)) ?: throw MapsMcp.Failure("Google 地圖找不到這條路，請把地址寫完整一點。")
    }

    /** 試一次金鑰能不能用（走路不含路況，最便宜） */
    fun tryKey(): MapsMcp.Way = way("台北車站", "台北101", TravelMode.WALK)

    /** 金鑰、出發地都清掉 */
    fun clear() { key = ""; prefs.edit().clear().apply() }

    companion object {
        const val HERE = "現在位置"
        const val KEY_PAGE = "https://mapsplatform.google.com/maps-demo-key/"
        /** 免費金鑰一天可以查幾次 */
        const val FREE_PER_DAY = 100

        private val STREET = Regex("(路|街|大道|巷|段).*\\d+.*號|\\d+號")
        /** 訊息看起來是地址就回傳那一行，不是就回傳空字串 */
        fun addressIn(message: String?): String = message.orEmpty().lines().map { it.trim() }.firstOrNull { STREET.containsMatchIn(it) }?.take(120).orEmpty()
    }
}

/** 按「現在位置」時問手機一次；不會在背景取得，也不會記下來 */
object Here {
    val PERMISSIONS = listOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)

    fun allowed(c: Context) = PERMISSIONS.any { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    /** 「緯度,經度」；抓不到 = null */
    @SuppressLint("MissingPermission")
    suspend fun find(c: Context): String? {
        if (!allowed(c)) return null
        val lm = c.getSystemService(LocationManager::class.java)
        val providers = lm.getProviders(true).filter { it != LocationManager.PASSIVE_PROVIDER }
        fun Location.fresh() = SystemClock.elapsedRealtimeNanos() - elapsedRealtimeNanos < FRESH_NS
        fun last() = providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.filter { it.fresh() }.minByOrNull { it.accuracy }
        last()?.let { return text(it) }
        val provider = listOf("fused", LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).firstOrNull { it in providers } ?: return null
        return withTimeoutOrNull(WAIT_MS) { runCatching { once(lm, provider) }.getOrNull() }?.let(::text)
    }

    @SuppressLint("MissingPermission")
    private suspend fun once(lm: LocationManager, provider: String): Location? = suspendCancellableCoroutine { done ->
        if (Build.VERSION.SDK_INT >= 30) {
            val stop = CancellationSignal()
            done.invokeOnCancellation { stop.cancel() }
            lm.getCurrentLocation(provider, stop, Runnable::run) { if (done.isActive) done.resume(it) }
        } else {
            val listener = object : LocationListener {
                override fun onLocationChanged(l: Location) { lm.removeUpdates(this); if (done.isActive) done.resume(l) }
                override fun onProviderDisabled(p: String) = Unit
                override fun onProviderEnabled(p: String) = Unit
                @Deprecated("Android 10 以前還會呼叫") override fun onStatusChanged(p: String?, s: Int, e: Bundle?) = Unit
            }
            done.invokeOnCancellation { lm.removeUpdates(listener) }
            lm.requestLocationUpdates(provider, 0L, 0f, listener, Looper.getMainLooper())
        }
    }

    private fun text(l: Location) = String.format(Locale.US, "%.5f,%.5f", l.latitude, l.longitude)

    private const val WAIT_MS = 12_000L
    private const val FRESH_NS = 120_000_000_000L
}
