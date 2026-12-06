package com.kamaje122.kamaline.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import com.kamaje122.kamaline.ui.screens.HomeScreen
import com.kamaje122.kamaline.ui.screens.SettingsScreen
import com.kamaje122.kamaline.ui.theme.KamaLineTheme

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KamaLineTheme {
                var showSettings by rememberSaveable { mutableStateOf(false) }
                BackHandler(enabled = showSettings) { showSettings = false }
                if (showSettings) {
                    SettingsScreen(vm, onBack = { showSettings = false })
                } else {
                    HomeScreen(vm, onOpenSettings = { showSettings = true })
                }
            }
        }
    }
}
