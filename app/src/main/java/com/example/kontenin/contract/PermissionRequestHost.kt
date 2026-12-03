package com.example.kontenin.contract

/** UI/lifecycle-owned. Never retain this host in Application, repository or ViewModel. */
interface PermissionRequestHost {
    fun requestNotificationPermission(onResult: (RequestPermissionResult) -> Unit)
    fun requestExactAlarmPermission(onResult: (RequestPermissionResult) -> Unit)
}

/** Pre-integration host: cancellation is explicit, never pretends to grant OS permission. */
object CancelledPermissionRequestHost : PermissionRequestHost {
    override fun requestNotificationPermission(onResult: (RequestPermissionResult) -> Unit) =
        onResult(RequestPermissionResult.Cancelled)
    override fun requestExactAlarmPermission(onResult: (RequestPermissionResult) -> Unit) =
        onResult(RequestPermissionResult.Cancelled)
}

/** Optional preview controls; production permission status remains OS-owned. */
interface PermissionPreview {
    fun setNotificationPermission(status: PermissionStatus)
    fun setExactAlarmPermission(status: PermissionStatus)
}
