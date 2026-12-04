package com.example.kontenin.backup

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.example.kontenin.contract.*
import com.example.kontenin.data.RoomJobGateway
import com.example.kontenin.data.local.*
import com.example.kontenin.reminder.*
import com.example.kontenin.util.FixedClock
import kotlinx.coroutines.CompletableDeferred
import java.time.Instant

internal class BackupTestFixture : AutoCloseable {
    val db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), KonteninDatabase::class.java).build()
    val dao = db.jobDao()
    val clock = FixedClock(Instant.parse("2026-12-05T00:00:00Z"))
    val jobs = RoomJobGateway(dao, clock)
    val port = Port()
    val scheduler = ReminderSchedulerImpl(port, ReminderTimeCalculator(clock)) { jobs }
    val engine = BackupEngine(dao, scheduler, scheduler, clock)
    val old = JobEntity(7, "Ayu", "Bima", 21000, 600, 120, "Akad", "Bandung\nIndonesia", "https://maps.example/", "Instagram", 5000000, 1000000, "Catatan 🇮🇩", 1700000000000, 1700000000001)
    val incoming = old.copy(id = 9_000_000_000L, namaPengantin1 = "Dewi", dibayar = 3000000)
    suspend fun seed() { dao.insert(old); scheduler.recover(RecoveryReason.STARTUP) }
    suspend fun token(rows: List<JobEntity> = listOf(incoming)): ImportSnapshotToken {
        val doc = BackupDocument("kontenin", 1, clock.nowEpochMillis(), rows.map { it.toBackupJob() })
        return (engine.validateSnapshot(BackupSerializer().encode(doc).byteInputStream()) as ImportValidationResult.Valid).token
    }
    override fun close() = db.close()
    class Port : ReminderAlarmPort {
        val alarms = mutableMapOf<ReminderKey, ReminderAlarm>()
        var failSchedule = false
        var failCancel = false
        var throwSchedule = false
        var entered: CompletableDeferred<Unit>? = null
        var release: CompletableDeferred<Unit>? = null
        override suspend fun registeredKeys() = alarms.keys.toSet()
        override suspend fun capabilities() = ReminderCapabilities(true, true)
        override suspend fun schedule(alarm: ReminderAlarm, precision: AlarmPrecision): AlarmResult {
            if (throwSchedule) error("Injected scheduler failure")
            if (failSchedule) return AlarmResult.Failed
            alarms[alarm.key] = alarm
            return AlarmResult.Scheduled(precision)
        }
        override suspend fun cancel(key: ReminderKey): AlarmResult {
            entered?.complete(Unit)
            release?.await()
            if (failCancel) return AlarmResult.Failed
            alarms.remove(key)
            return AlarmResult.Cancelled
        }
    }
}
