package com.example.kontenin.demo

import com.example.kontenin.contract.*

/** No Activity or OS launcher. Only changes the shared demo permission state. */
class DemoPermissionRequestHost(private val reminder: DemoReminderGateway) : PermissionRequestHost {
    override fun requestNotificationPermission(onResult: (RequestPermissionResult) -> Unit) {
        val granted = reminder.scenario != DemoScenario.SAVE_ERROR
        reminder.setNotificationPermission(if (granted) PermissionStatus.Granted else PermissionStatus.Denied)
        onResult(if (granted) RequestPermissionResult.Granted else RequestPermissionResult.Denied)
    }
    override fun requestExactAlarmPermission(onResult: (RequestPermissionResult) -> Unit) {
        reminder.setExactAlarmPermission(PermissionStatus.Granted)
        onResult(RequestPermissionResult.Granted)
    }
}
