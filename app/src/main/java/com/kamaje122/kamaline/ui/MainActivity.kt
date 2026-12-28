package com.kamaje122.kamaline.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.kamaje122.kamaline.data.Filter
import com.kamaje122.kamaline.km
import com.kamaje122.kamaline.permission.AppPermissions
import com.kamaje122.kamaline.ui.common.LockGate
import com.kamaje122.kamaline.ui.screens.BroadcastScreen
import com.kamaje122.kamaline.ui.screens.EditScreen
import com.kamaje122.kamaline.ui.screens.HomeScreen
import com.kamaje122.kamaline.ui.screens.SettingsScreen
import com.kamaje122.kamaline.ui.screens.SetupScreen
import com.kamaje122.kamaline.ui.theme.KamaLineTheme

/** 主畫面。頁面用字串堆疊記住：home、setup、settings、settings/分類、edit/代號、broadcast。 */
class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels { MainViewModel.factory(application) }
    private var request by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) request = intent.getStringExtra(EXTRA_FILTER)
        setContent {
            KamaLineTheme {
                Surface(Modifier.fillMaxSize()) {
                    LockGate {
                        var stack by rememberSaveable(stateSaver = listSaver<List<String>, String>({ it }, { it })) {
                            mutableStateOf(if (km.settings.current.setupDone) listOf("home") else listOf("home", "setup"))
                        }
                        request?.let { r ->
                            request = null
                            when (r) {
                                "setup" -> stack = listOf("home", "setup")
                                "waiting" -> { vm.filter.value = Filter.Waiting; stack = listOf("home") }
                                "lost" -> { vm.filter.value = Filter.Lost; stack = listOf("home") }
                                "today" -> { vm.filter.value = Filter.Today; stack = listOf("home") }
                                else -> stack = listOf("home")
                            }
                        }
                        val go: (String) -> Unit = { stack = stack + it }
                        val back: () -> Unit = {
                            // 教學看過就好，不管用哪一種方式離開，下次都不再自動跳出來
                            if (stack.last() == "setup") vm.set { it.copy(setupDone = true) }
                            stack = stack.dropLast(1).ifEmpty { listOf("home") }
                        }
                        BackHandler(enabled = stack.size > 1, onBack = back)
                        val page = stack.last()
                        // 每一版第一次打開時，把還沒開的權限一次列出來（解鎖後、在首頁時才跳，不打斷教學）
                        LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                            if (stack.last() == "home" && AppPermissions.due(this@MainActivity) > 0) AppPermissions.open(this@MainActivity)
                        }
                        when {
                            page == "setup" -> SetupScreen(vm, onDone = back)
                            page.startsWith("settings") -> SettingsScreen(vm, page.substringAfter('/', ""), go, back)
                            page.startsWith("edit/") -> EditScreen(vm, page.substringAfter('/'), back)
                            page == "broadcast" -> BroadcastScreen(vm, back)
                            else -> HomeScreen(vm, go)
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent); request = intent.getStringExtra(EXTRA_FILTER) ?: ""
    }

    companion object { const val EXTRA_FILTER = "filter" }
}
