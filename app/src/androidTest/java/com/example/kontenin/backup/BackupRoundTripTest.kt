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
