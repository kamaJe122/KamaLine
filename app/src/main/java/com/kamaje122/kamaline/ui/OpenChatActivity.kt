package com.kamaje122.kamaline.ui

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import com.kamaje122.kamaline.util.KeyUtil
import com.kamaje122.kamaline.util.LinkBuilder

/** 透明跳板（Trampoline Activity）：處理 kamaline://open 與 kamaline://reply。 */
class OpenChatActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handle(intent)
        finish()
    }

    private fun handle(intent: Intent?) {
        val uri = intent?.data
        val key = uri?.getQueryParameter(LinkBuilder.PARAM_KEY)
        if (uri?.scheme != LinkBuilder.SCHEME || !KeyUtil.isValidKey(key)) {
            Toast.makeText(applicationContext, "連結格式不正確", Toast.LENGTH_SHORT).show()
            return
        }
        when (uri.host) {
            LinkBuilder.HOST_REPLY -> startActivity(QuickReplyActivity.intent(this, key!!))
            else -> ChatLauncher.open(this, key!!)
        }
    }
}
