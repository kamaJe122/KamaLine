package com.kamaje122.kamaline.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 所有設定集中在這裡，設定頁一次列出。 */
data class AppSettings(
    val storePreview: Boolean = true,
    val includeGroups: Boolean = true,
    val autoCheckUpdate: Boolean = true,
)

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("km_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state: StateFlow<AppSettings> = _state.asStateFlow()
    val current: AppSettings get() = _state.value

    private fun read() = AppSettings(
        storePreview = prefs.getBoolean(K_PREVIEW, true),
        includeGroups = prefs.getBoolean(K_GROUPS, true),
        autoCheckUpdate = prefs.getBoolean(K_AUTO_UPDATE, true),
    )

    fun setStorePreview(v: Boolean) = put(K_PREVIEW, v)
    fun setIncludeGroups(v: Boolean) = put(K_GROUPS, v)
    fun setAutoCheckUpdate(v: Boolean) = put(K_AUTO_UPDATE, v)

    private fun put(k: String, v: Boolean) {
        prefs.edit().putBoolean(k, v).apply()
        _state.value = read()
    }

    private companion object {
        const val K_PREVIEW = "store_preview"
        const val K_GROUPS = "include_groups"
        const val K_AUTO_UPDATE = "auto_check_update"
    }
}
