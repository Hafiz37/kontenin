package com.example.kontenin.data.settings

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.runBlocking

class SettingsStore(
    private val context: Context,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    private val prefs: SharedPreferences = context.getSharedPreferences("kontenin_settings", Context.MODE_PRIVATE)
    private val _notificationPermissionAsked = MutableStateFlow(prefs.getBoolean("notification_permission_asked", false))
    val notificationPermissionAskedFlow: Flow<Boolean> = _notificationPermissionAsked.asStateFlow()

    val notificationPermissionAsked: Boolean
        get() = prefs.getBoolean("notification_permission_asked", false)

    suspend fun setNotificationPermissionAsked(asked: Boolean) {
        prefs.edit().putBoolean("notification_permission_asked", asked).apply()
        _notificationPermissionAsked.value = asked
    }
}