package com.kamaje122.kamaline.maps

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Google 官方的地圖 MCP 伺服器（一次 POST 的 JSON-RPC）。
 * 這裡只管怎麼問、怎麼讀答案；金鑰和要問什麼由 [GoogleMaps] 決定
 */
object MapsMcp {
    /** 只有測試會改 */
    internal var endpoint = "https://mapstools.googleapis.com/mcp"

    /** 可以直接給使用者看的失敗原因 */
    class Failure(message: String) : Exception(message)

    data class Way(val seconds: Int, val meters: Int) {
        /** 無條件進位的分鐘 */
        val minutes get() = maxOf(1, (seconds + 59) / 60)
    }

    // ── 問題 ─────────────────────────────────────────────────────

    private val POINT = Regex("""\s*(-?\d{1,2}\.\d+)\s*,\s*(-?\d{1,3}\.\d+)\s*""")

    /** 地址、地名或「緯度,經度」 */
    fun place(text: String): JSONObject = POINT.matchEntire(text)?.let { m ->
        JSONObject().put("latLng", JSONObject().put("latitude", m.groupValues[1].toDouble()).put("longitude", m.groupValues[2].toDouble()))
    } ?: JSONObject().put("address", text.trim())

    /** 現在出發要多久 */
    fun wayQuestion(from: String, to: String, mode: TravelMode): JSONObject = JSONObject().apply {
        put("origin", place(from))
        put("destination", place(to))
        put("travelMode", mode.key)
        // 有路況可言的才問路況（這種查詢比較貴）
        if (mode == TravelMode.DRIVE || mode == TravelMode.SCOOTER) put("routingPreference", "ROUTING_PREFERENCE_TRAFFIC_AWARE_OPTIMAL")
    }

    // ── 答案 ─────────────────────────────────────────────────────

    /** 第一條路線；沒有路 = null */
    fun way(answer: JSONObject): Way? {
        val first = answer.optJSONArray("routes")?.optJSONObject(0) ?: return null
        val seconds = first.optString("duration").trim().removeSuffix("s").toDoubleOrNull() ?: return null
        return if (seconds <= 0) null else Way(Math.ceil(seconds).toInt(), first.optInt("distanceMeters"))
    }

    internal fun unwrap(http: Int, body: String): JSONObject {
        // 也可能包成 event stream
        val text = body.trim().let { if (it.startsWith("{")) it else it.substringAfter("data:", "").trim() }
        try {
            val all = JSONObject(text)
            all.optJSONObject("error")?.let { throw failure(http, it.optString("message")) }
            val result = all.getJSONObject("result")
            val said = result.optJSONArray("content")?.optJSONObject(0)?.optString("text").orEmpty()
            if (result.optBoolean("isError")) throw failure(http, said)
            return result.optJSONObject("structuredContent") ?: JSONObject(said)
        } catch (e: JSONException) {
            throw failure(http, "")
        }
    }

    private fun failure(http: Int, said: String): Failure {
        val s = said.lowercase()
        return Failure(when {
            "api key not valid" in s || "api key expired" in s -> "金鑰不對，請重新複製貼上一次。"
            http == 429 || "quota" in s || "resource_exhausted" in s || "rate limit" in s -> "今天的免費次數用完了，明天會恢復。"
            http == 401 || http == 403 || "permission denied" in s || "has not been used" in s || "is disabled" in s ->
                "這把金鑰不能用在 Google 地圖 MCP。請用 Maps Demo Key，或在 Google Cloud 啟用「Maps Grounding Lite API」。"
            http >= 500 -> "Google 地圖暫時沒有回應，請晚點再試。"
            else -> "Google 地圖查不到：" + said.ifEmpty { "HTTP $http" }
        })
    }

    // ── 連線（要在背景執行緒）────────────────────────────────────

    fun call(key: String, tool: String, arguments: JSONObject): JSONObject {
        var conn: HttpURLConnection? = null
        try {
            val body = JSONObject().put("jsonrpc", "2.0").put("id", 1).put("method", "tools/call")
                .put("params", JSONObject().put("name", tool).put("arguments", arguments)).toString().toByteArray()
            conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                connectTimeout = 5_000
                readTimeout = 10_000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Accept", "application/json, text/event-stream")
                setRequestProperty("X-Goog-Api-Key", key)
                setFixedLengthStreamingMode(body.size)
            }
            conn.outputStream.use { it.write(body) }
            val http = conn.responseCode
            val answer = (if (http < 400) conn.inputStream else conn.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty()
            return unwrap(http, answer)
        } catch (e: IOException) {
            throw Failure("連不到 Google 地圖，請檢查網路。")
        } catch (e: IllegalArgumentException) {
            throw Failure("金鑰裡有不能用的字，請重新複製貼上一次。")
        } finally {
            conn?.disconnect()
        }
    }
}

/** 交通方式；[key] 是 Google 的名稱 */
enum class TravelMode(val key: String, val text: String) {
    DRIVE("DRIVE", "開車"), SCOOTER("TWO_WHEELER", "機車"), TRANSIT("TRANSIT", "大眾運輸"), WALK("WALK", "走路");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: DRIVE
    }
}
