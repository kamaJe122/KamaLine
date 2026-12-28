package com.kamaje122.kamaline.maps

import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONArray
import org.json.JSONObject
import java.util.Collections

/** 假的 Google 地圖伺服器，照官方工具說明的格式回答 */
class FakeMaps : AutoCloseable {
    @Volatile var minutes = 23
    @Volatile var broken = false
    val questions: MutableList<JSONObject> = Collections.synchronizedList(mutableListOf())
    private val server = MockWebServer()
    private val before = MapsMcp.endpoint

    init {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest) =
                if (broken) MockResponse().setResponseCode(503).setBody("down") else MockResponse().setBody(answer(request).toString())
        }
        server.start()
        MapsMcp.endpoint = server.url("/mcp").toString()
    }

    private fun answer(request: RecordedRequest): JSONObject {
        val q = JSONObject(request.body.readUtf8())
        val result = JSONObject()
        val text = if (request.getHeader("X-Goog-Api-Key") != KEY) {
            result.put("isError", true)
            "API key not valid. Please pass a valid API key."
        } else {
            questions += q.getJSONObject("params").getJSONObject("arguments")
            """{"routes":[{"duration":"${minutes * 60 - 10}s","distanceMeters":9800}]}"""
        }
        result.put("content", JSONArray().put(JSONObject().put("type", "text").put("text", text)))
        return JSONObject().put("jsonrpc", "2.0").put("id", q.get("id")).put("result", result)
    }

    override fun close() { MapsMcp.endpoint = before; server.shutdown() }

    companion object { const val KEY = "good-key" }
}
