package com.kamaje122.kamaline.util

import android.net.Uri
import com.kamaje122.kamaline.data.ChatEntity

/** 產生與解析各種連結。 */
object LinkBuilder {
    const val SCHEME = "kamaline"
    const val HOST_OPEN = "open"
    const val HOST_REPLY = "reply"
    const val PARAM_KEY = "c"
    const val PARAM_TEXT = "t"

    /** GitHub Pages 轉址頁（Notion 比較好點）。若改用 kamaline-link repo，只要改這一行。 */
    const val WEB_BASE = "https://kamaje122.github.io/KamaLine/"

    fun openLink(id: String) = "$SCHEME://$HOST_OPEN?$PARAM_KEY=$id"
    fun replyLink(id: String, text: String = "") =
        "$SCHEME://$HOST_REPLY?$PARAM_KEY=$id" + if (text.isEmpty()) "" else "&$PARAM_TEXT=${Uri.encode(text)}"

    /** 代號放在 # 後面：瀏覽器不會把這一段送到伺服器。 */
    fun webLink(id: String) = "$WEB_BASE#$PARAM_KEY=$id"
    fun webReplyLink(id: String, text: String = "") =
        "$WEB_BASE#r=$id" + if (text.isEmpty()) "" else "&$PARAM_TEXT=${Uri.encode(text)}"

    data class Target(val code: String, val reply: Boolean, val text: String)

    /** 解析外面傳進來的網址；格式怪異一律回傳 null，不會閃退。 */
    fun parse(uri: Uri?): Target? {
        if (uri == null || uri.scheme != SCHEME || uri.isOpaque) return null
        val code = runCatching { uri.getQueryParameter(PARAM_KEY) }.getOrNull()?.lowercase()
        if (!KeyUtil.isValidKey(code)) return null
        val text = runCatching { uri.getQueryParameter(PARAM_TEXT) }.getOrNull().orEmpty().take(500)
        return Target(code!!, uri.host == HOST_REPLY, text)
    }
}

/** 一次複製多個聊天室的各種格式。 */
object LinkFormats {
    enum class Kind(val label: String, val hint: String) {
        PLAIN("只有連結", "一行一個，貼哪裡都行"),
        NAMED("名稱＋連結", "Amy　https://…"),
        NOTION("Notion 連結", "貼上後名稱可以直接點"),
        TABLE("Notion 表格", "名稱、開啟、回覆、備註"),
        SHEET("試算表", "貼進 Google 試算表或 Excel"),
    }

    fun text(kind: Kind, chats: List<ChatEntity>, name: (ChatEntity) -> String): String = when (kind) {
        Kind.PLAIN -> chats.joinToString("\n") { LinkBuilder.webLink(it.linkId) }
        Kind.NAMED -> chats.joinToString("\n") { "${name(it)}　${LinkBuilder.webLink(it.linkId)}" }
        Kind.NOTION -> chats.joinToString("\n") { "[💬 ${md(name(it))}](${LinkBuilder.webLink(it.linkId)})" }
        Kind.TABLE -> "| 名稱 | 開啟 | 回覆 | 備註 |\n| --- | --- | --- | --- |\n" + chats.joinToString("\n") {
            "| ${cell(name(it))} | [打開聊天室](${LinkBuilder.webLink(it.linkId)}) | [快速回覆](${LinkBuilder.webReplyLink(it.linkId)}) | ${cell(it.note)} |"
        }
        Kind.SHEET -> "名稱\t開啟聊天室\t快速回覆\t備註\n" + chats.joinToString("\n") {
            listOf(name(it), LinkBuilder.webLink(it.linkId), LinkBuilder.webReplyLink(it.linkId), it.note).joinToString("\t") { v -> tsv(v) }
        }
    }

    /** Notion 和試算表都吃 HTML，貼上時名稱會直接變成連結。 */
    fun html(kind: Kind, chats: List<ChatEntity>, name: (ChatEntity) -> String): String? = when (kind) {
        Kind.PLAIN, Kind.NAMED -> null
        Kind.NOTION -> chats.joinToString("") { "<p><a href=\"${esc(LinkBuilder.webLink(it.linkId))}\">💬 ${esc(name(it))}</a></p>" }
        Kind.TABLE, Kind.SHEET -> "<table><tr><th>名稱</th><th>開啟</th><th>回覆</th><th>備註</th></tr>" + chats.joinToString("") {
            "<tr><td>${esc(name(it))}</td><td><a href=\"${esc(LinkBuilder.webLink(it.linkId))}\">打開聊天室</a></td>" +
                "<td><a href=\"${esc(LinkBuilder.webReplyLink(it.linkId))}\">快速回覆</a></td><td>${esc(it.note)}</td></tr>"
        } + "</table>"
    }

    private fun md(s: String) = s.replace("[", "［").replace("]", "］").replace("\n", " ")
    private fun cell(s: String) = md(s).replace("|", "｜")
    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun tsv(s: String) = safeCell(s.replace('\t', ' ').replace('\n', ' '))

    /** 開頭是 = + - @ 的文字會被試算表當成公式，前面加上單引號。 */
    fun safeCell(s: String) = if (s.isNotEmpty() && s[0] in "=+-@") "'$s" else s
}
