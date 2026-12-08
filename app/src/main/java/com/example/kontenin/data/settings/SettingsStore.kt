package com.example.kontenin.data.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking

enum class ThemeMode(val storageValue: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    companion object {
        fun fromStorage(value: String?): ThemeMode =
            entries.firstOrNull { it.storageValue == value } ?: SYSTEM
    }
}

class SettingsStore(
    private val context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    private val prefs: SharedPreferences = context.getSharedPreferences("kontenin_settings", Context.MODE_PRIVATE)
    private val _notificationPermissionAsked = MutableStateFlow(prefs.getBoolean("notification_permission_asked", false))
    val notificationPermissionAskedFlow: Flow<Boolean> = _notificationPermissionAsked.asStateFlow()

    private val _themeMode = MutableStateFlow(
        ThemeMode.fromStorage(prefs.getString("theme_mode", ThemeMode.SYSTEM.storageValue))
    )
    val themeModeFlow: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    val themeMode: ThemeMode
        get() = _themeMode.value

    fun setThemeMode(mode: ThemeMode) {
        prefs.edit().putString("theme_mode", mode.storageValue).apply()
        _themeMode.value = mode
    }

    val notificationPermissionAsked: Boolean
        get() = prefs.getBoolean("notification_permission_asked", false)

    suspend fun setNotificationPermissionAsked(asked: Boolean) {
        prefs.edit().putBoolean("notification_permission_asked", asked).apply()
        _notificationPermissionAsked.value = asked
    }
}