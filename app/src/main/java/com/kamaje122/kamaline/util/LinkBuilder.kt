package com.kamaje122.kamaline.util

/** 產生各種連結。 */
object LinkBuilder {
    const val SCHEME = "kamaline"
    const val HOST_OPEN = "open"
    const val HOST_REPLY = "reply"
    const val PARAM_KEY = "c"

    /** GitHub Pages 轉址頁（Notion 比較好點）。若改用 kamaline-link repo，只要改這一行。 */
    const val WEB_BASE = "https://kamaje122.github.io/KamaLine/"

    fun openLink(key: String) = "$SCHEME://$HOST_OPEN?$PARAM_KEY=$key"
    fun replyLink(key: String) = "$SCHEME://$HOST_REPLY?$PARAM_KEY=$key"
    fun webLink(key: String) = "$WEB_BASE?$PARAM_KEY=$key"
}
