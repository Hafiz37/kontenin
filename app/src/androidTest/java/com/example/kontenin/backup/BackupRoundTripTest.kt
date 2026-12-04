package com.example.kontenin.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.kontenin.contract.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.io.OutputStream
import java.io.IOException

@RunWith(AndroidJUnit4::class)
class BackupRoundTripTest {
    @Test fun exportDeleteImportRestoresAllFieldsIdsAndFutureAlarms() = runBlocking {
        BackupTestFixture().use { f ->
            f.seed()
            val expectedAlarms = f.port.alarms.toMap()
            val file = File.createTempFile("backup", ".json")
            try {
                file.outputStream().use { assertEquals(BackupWriteResult.Written(1), f.engine.exportSnapshot(it)) }
                f.scheduler.cancel(f.old.id)
                f.dao.replaceAll(emptyList())
                val validated = file.inputStream().use { f.engine.validateSnapshot(it) } as ImportValidationResult.Valid
                assertEquals(ImportResult.Success(1), f.engine.commit(validated.token))
                assertEquals(listOf(f.old), f.dao.snapshot())
                assertEquals(expectedAlarms, f.port.alarms)
                assertEquals(4, f.port.alarms.size)
                assertTrue(f.port.alarms.values.all { it.triggerAtMillis > f.clock.nowEpochMillis() })
            } finally { file.delete() }
        }
    }

    @Test fun thousandJobsRoundTripAndRecoveryRetryPreserveEveryRow() = runBlocking {
        BackupTestFixture().use { f ->
            val rows = (1L..1000L).map { f.old.copy(id = it, catatan = "Job $it 🇮🇩") }
            f.dao.replaceAll(rows)
            val output = java.io.ByteArrayOutputStream()
            assertEquals(BackupWriteResult.Written(1000), f.engine.exportSnapshot(output))
            f.dao.replaceAll(emptyList())
            val validated = f.engine.validateSnapshot(output.toByteArray().inputStream()) as ImportValidationResult.Valid
            assertEquals(1000, validated.jobCount)
            f.port.failSchedule = true
            assertEquals(ImportResult.Success(1000, true), f.engine.commit(validated.token))
            assertEquals(rows, f.dao.snapshot().sortedBy { it.id })
            f.dao.updatePayment(500, 123, 456)
            f.port.failSchedule = false
            assertFalse(f.engine.retryReminderRecovery().needsRecovery)
            assertEquals(4000, f.port.alarms.size)
            assertEquals(rows.map { if (it.id == 500L) it.copy(dibayar = 123, updatedAt = 456) else it },
                f.dao.snapshot().sortedBy { it.id })
            assertEquals(BackupFailure.INVALID_TOKEN, (f.engine.commit(validated.token) as ImportResult.Error).reason)
        }
    }

    @Test fun highIdAdvancesNextGeneratedId() = runBlocking {
        BackupTestFixture().use { f ->
            assertEquals(ImportResult.Success(1), f.engine.commit(f.token()))
            val next = f.dao.insert(f.old.copy(id = 0))
            assertTrue(next > f.incoming.id)
            assertEquals(2, f.dao.snapshot().size)
        }
    }

    @Test fun writeFailureIsNotSuccessAndStreamsRemainCallerOwned() = runBlocking {
        BackupTestFixture().use { f ->
            f.seed()
            var closed = false
            val stream = object : OutputStream() {
                override fun write(b: Int) { throw IOException("disk full") }
                override fun close() { closed = true }
            }
            assertEquals(BackupWriteResult.Failed(BackupFailure.IO), f.engine.exportSnapshot(stream))
            assertFalse(closed)
            assertEquals(listOf(f.old), f.dao.snapshot())
        }
    }
    @Test fun maximumLongIdStillAllowsNewJobsEvenAfterReplacement() = runBlocking {
        BackupTestFixture().use { f ->
            assertEquals(ImportResult.Success(1), f.engine.commit(f.token(listOf(f.incoming.copy(id = Long.MAX_VALUE)))))
            val next = f.dao.insert(f.old.copy(id = 0))
            assertTrue(next > 0 && next < Long.MAX_VALUE)
            assertEquals(2, f.dao.snapshot().size)
            assertEquals(ImportResult.Success(0), f.engine.commit(f.token(emptyList())))
            assertTrue(f.dao.insert(f.old.copy(id = 0)) > 0)
        }
    }

}
