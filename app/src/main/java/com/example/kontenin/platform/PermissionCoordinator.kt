package com.example.kontenin.platform

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.ComponentActivity
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.example.kontenin.contract.PermissionRequestHost
import com.example.kontenin.contract.PermissionStatus
import com.example.kontenin.contract.RequestPermissionResult
import com.example.kontenin.data.settings.SettingsStore
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PermissionCoordinator(
    private val activity: ComponentActivity,
    private val settingsStore: SettingsStore,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main
) : PermissionRequestHost, DefaultLifecycleObserver {

    private val _notificationStatus = MutableStateFlow<PermissionStatus>(PermissionStatus.NotRequested)
    val notificationStatus = _notificationStatus.asStateFlow()

    private val _exactAlarmStatus = MutableStateFlow<PermissionStatus>(PermissionStatus.NotRequested)
    val exactAlarmStatus = _exactAlarmStatus.asStateFlow()

    private var notificationLauncher: ActivityResultLauncher<String>? = null
    private var exactAlarmLauncher: ActivityResultLauncher<Intent>? = null

    private var pendingNotificationCallback: ((RequestPermissionResult) -> Unit)? = null
    private var pendingExactAlarmCallback: ((RequestPermissionResult) -> Unit)? = null

    private val coroutineScope = CoroutineScope(dispatcher)

    init {
        activity.lifecycle.addObserver(this)
        setupLaunchers()
        loadInitialStatus()
    }

    private fun setupLaunchers() {
        notificationLauncher = activity.registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val result = if (granted) RequestPermissionResult.Granted else RequestPermissionResult.Denied
            pendingNotificationCallback?.invoke(result)
            pendingNotificationCallback = null
            refreshNotificationStatus()
        }

        exactAlarmLauncher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val granted = checkExactAlarmPermission(activity)
            val permissionResult = if (granted) RequestPermissionResult.Granted else RequestPermissionResult.Denied
            pendingExactAlarmCallback?.invoke(permissionResult)
            pendingExactAlarmCallback = null
            refreshExactAlarmStatus()
        }
    }

    private fun loadInitialStatus() {
        coroutineScope.launch {
            val notifAsked = settingsStore.notificationPermissionAsked
            val notifStatus = if (notifAsked) checkNotificationPermission(activity) else false
            _notificationStatus.value = if (notifAsked) {
                if (notifStatus) PermissionStatus.Granted else PermissionStatus.Denied
            } else {
                PermissionStatus.NotRequested
            }

            _exactAlarmStatus.value = if (checkExactAlarmPermission(activity)) PermissionStatus.Granted else PermissionStatus.Denied
        }
    }

    override fun onResume(owner: LifecycleOwner) {
        coroutineScope.launch {
            refreshNotificationStatus()
            refreshExactAlarmStatus()
        }
    }

    private fun refreshNotificationStatus() {
        val granted = checkNotificationPermission(activity)
        _notificationStatus.value = if (granted) PermissionStatus.Granted else PermissionStatus.Denied
    }

    private fun refreshExactAlarmStatus() {
        val granted = checkExactAlarmPermission(activity)
        _exactAlarmStatus.value = if (granted) PermissionStatus.Granted else PermissionStatus.Denied
    }

    override fun requestNotificationPermission(onResult: (RequestPermissionResult) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val currentStatus = checkNotificationPermission(activity)
            if (currentStatus) {
                onResult(RequestPermissionResult.Granted)
                coroutineScope.launch { settingsStore.setNotificationPermissionAsked(true) }
                return
            }

            val alreadyAsked = settingsStore.notificationPermissionAsked
            if (alreadyAsked) {
                onResult(RequestPermissionResult.Denied)
                return
            }

            pendingNotificationCallback = onResult
            notificationLauncher?.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            onResult(RequestPermissionResult.Granted)
            coroutineScope.launch { settingsStore.setNotificationPermissionAsked(true) }
        }
    }

    override fun requestExactAlarmPermission(onResult: (RequestPermissionResult) -> Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val currentStatus = checkExactAlarmPermission(activity)
            if (currentStatus) {
                onResult(RequestPermissionResult.Granted)
                return
            }

            pendingExactAlarmCallback = onResult
            val intent = android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM
                .let { Intent(it).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) } }
            exactAlarmLauncher?.launch(intent)
        } else {
            onResult(RequestPermissionResult.Granted)
        }
    }

    fun checkNotificationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            return context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        }
        return true
    }

    fun checkExactAlarmPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
            return alarmManager.canScheduleExactAlarms()
        }
        return true
    }
}