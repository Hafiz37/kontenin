package com.example.kontenin.reminder

import com.example.kontenin.contract.*

/** Until B wires the device port, report unavailable reminders instead of false success. */
class UnavailableAlarmPort : ReminderAlarmPort {
    override suspend fun registeredKeys(): Set<ReminderKey> = emptySet()
    override suspend fun capabilities() = ReminderCapabilities(false, false)
    override suspend fun schedule(alarm: ReminderAlarm, precision: AlarmPrecision) = AlarmResult.Failed
    override suspend fun cancel(key: ReminderKey) = AlarmResult.Cancelled
}
