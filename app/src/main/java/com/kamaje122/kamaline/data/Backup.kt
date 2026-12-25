package com.kamaje122.kamaline.data

import android.util.Base64
import com.kamaje122.kamaline.util.KeyUtil
import com.kamaje122.kamaline.util.LinkBuilder
import com.kamaje122.kamaline.util.LinkFormats
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** 匯出／匯入。備份檔可以加密碼（AES-GCM），換手機或兩支手機同步清單都用它。 */
object Backup {
    class BadPassword : Exception("密碼不對，或檔案已損壞")
    class NeedPassword : Exception("這個備份檔有密碼")
    data class Content(val chats: List<ChatEntity>, val aliases: List<AliasEntity>, val settings: AppSettings?)

    private const val FORMAT = "kamaline-backup"
    private const val ROUNDS = 120_000

    fun export(chats: List<ChatEntity>, aliases: List<AliasEntity>, settings: AppSettings, password: String = ""): String {
        val body = JSONObject().put("format", FORMAT).put("version", 1)
            .put("chats", JSONArray(chats.map { toJson(it) }))
            .put("aliases", JSONArray(aliases.map { JSONObject().put("code", it.code).put("target", it.target) }))
            // 上鎖密碼和自動化密語不放進備份
            .put("settings", settings.copy(pinHash = "", automationToken = "", automation = false).toJson())
        if (password.isEmpty()) return body.toString(1)
        val salt = random(16); val iv = random(12)
        val c = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key(password, salt), GCMParameterSpec(128, iv)) }
        return JSONObject().put("format", "$FORMAT-encrypted").put("version", 1).put("salt", b64(salt)).put("iv", b64(iv))
            .put("data", b64(c.doFinal(body.toString().toByteArray()))).toString(1)
    }

    fun import(text: String, password: String = ""): Content {
        var o = runCatching { JSONObject(text) }.getOrNull() ?: throw IllegalArgumentException("這不是 KamaLine 的備份檔")
        if (o.optString("format") == "$FORMAT-encrypted") {
            if (password.isEmpty()) throw NeedPassword()
            val plain = try {
                Cipher.getInstance("AES/GCM/NoPadding").run {
                    init(Cipher.DECRYPT_MODE, key(password, un64(o.getString("salt"))), GCMParameterSpec(128, un64(o.getString("iv"))))
                    doFinal(un64(o.getString("data")))
                }
            } catch (e: Exception) { throw BadPassword() }
            o = JSONObject(String(plain))
        }
        require(o.optString("format") == FORMAT) { "這不是 KamaLine 的備份檔" }
        val chats = o.optJSONArray("chats").objects().mapNotNull { fromJson(it) }
        val aliases = o.optJSONArray("aliases").objects().map { AliasEntity(it.getString("code"), it.getString("target")) }
            .filter { KeyUtil.isValidKey(it.code) && KeyUtil.isValidKey(it.target) }
        return Content(chats, aliases, o.optJSONObject("settings")?.let { AppSettings.fromJson(it) })
    }

    /** CSV 對照表，Excel 直接開不會亂碼。 */
    fun csv(chats: List<ChatEntity>, name: (ChatEntity) -> String, zone: ZoneId = ZoneId.systemDefault()): String {
        val fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
        fun time(ms: Long) = if (ms <= 0) "" else Instant.ofEpochMilli(ms).atZone(zone).format(fmt)
        val head = listOf("名稱", "分組", "標籤", "狀態", "備註", "電話", "預約日期", "最後訊息", "最後回覆", "開啟連結", "回覆連結")
        val rows = chats.map {
            listOf(
                name(it), it.folder, it.tags, Status.labels.getOrElse(it.status) { "" }, it.note, it.phone, time(it.dueAt),
                time(it.lastSeenAt), time(it.lastRepliedAt), LinkBuilder.webLink(it.linkId), LinkBuilder.webReplyLink(it.linkId),
            )
        }
        return "\uFEFF" + (listOf(head) + rows).joinToString("\r\n") { r -> r.joinToString(",") { "\"" + LinkFormats.safeCell(it).replace("\"", "\"\"") + "\"" } }
    }

    private fun toJson(c: ChatEntity) = JSONObject().apply {
        put("key", c.key); put("raw", c.rawKey); put("src", c.keySource); put("name", c.displayName); put("custom", c.customName ?: "")
        put("group", c.isGroup); put("seen", c.lastSeenAt); put("note", c.note); put("tags", c.tags); put("folder", c.folder)
        put("color", c.color); put("status", c.status); put("pinned", c.pinned); put("archived", c.archived); put("order", c.sortOrder)
        put("due", c.dueAt); put("expire", c.expire); put("birthday", c.birthday); put("phone", c.phone); put("code", c.codeName)
        put("noPreview", c.noPreview); put("alert", c.alert); put("confirm", c.confirmOpen); put("replied", c.lastRepliedAt)
        put("same", c.samePerson); put("identity", c.identity); put("slug", c.slug); put("link", c.linkCode)
        // 訊息內容刻意不匯出
    }

    private fun fromJson(o: JSONObject): ChatEntity? {
        val key = o.optString("key"); if (!KeyUtil.isValidKey(key)) return null
        return ChatEntity(
            key = key, rawKey = o.optString("raw"), keySource = o.optString("src", "TITLE"), displayName = o.optString("name"),
            customName = o.optString("custom").ifEmpty { null }, isGroup = o.optBoolean("group"), lastPreview = null, lastSeenAt = o.optLong("seen"),
            note = o.optString("note"), tags = o.optString("tags"), folder = o.optString("folder"), color = o.optInt("color"),
            status = o.optInt("status").coerceIn(0, 3), pinned = o.optBoolean("pinned"), archived = o.optBoolean("archived"), sortOrder = o.optInt("order"),
            dueAt = o.optLong("due"), expire = o.optInt("expire").coerceIn(0, 2), birthday = o.optString("birthday"), phone = o.optString("phone"),
            codeName = o.optString("code"), noPreview = o.optBoolean("noPreview"), alert = o.optInt("alert").coerceIn(0, 4),
            confirmOpen = o.optBoolean("confirm"), lastRepliedAt = o.optLong("replied"), samePerson = o.optBoolean("same"),
            identity = o.optString("identity"), slug = o.optString("slug"), linkCode = o.optString("link"),
        )
    }

    private fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).map { getJSONObject(it) }
    private fun random(n: Int) = ByteArray(n).also { SecureRandom().nextBytes(it) }
    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
    private fun un64(s: String) = Base64.decode(s, Base64.NO_WRAP)
    private fun key(p: String, salt: ByteArray) =
        SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(PBEKeySpec(p.toCharArray(), salt, ROUNDS, 256)).encoded, "AES")
}
