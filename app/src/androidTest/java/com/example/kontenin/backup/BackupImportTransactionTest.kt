package com.example.kontenin.backup

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.kontenin.contract.*
import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BackupImportTransactionTest {
    @Test fun invalidDiscardedAndLostTokensNeverChangeDataOrAlarms() = runBlocking {
        BackupTestFixture().use { f ->
            f.seed()
            val alarms = f.port.alarms.toMap()
            assertTrue(f.engine.validateSnapshot("broken".byteInputStream()) is ImportValidationResult.Invalid)
            val token = f.token()
            f.engine.discard(token)
            assertEquals(BackupFailure.INVALID_TOKEN, (f.engine.commit(token) as ImportResult.Error).reason)
            val lost = f.token()
            val restarted = BackupEngine(f.dao, f.scheduler, f.scheduler, f.clock)
            assertEquals(BackupFailure.INVALID_TOKEN, (restarted.commit(lost) as ImportResult.Error).reason)
            assertEquals(listOf(f.old), f.dao.snapshot())
            assertEquals(alarms, f.port.alarms)
        }
    }

    @Test fun actualSqlFailureAfterDeleteAndPartialInsertRollsBackAndRestoresAlarms() = runBlocking {
        BackupTestFixture().use { f ->
            f.seed()
            val alarms = f.port.alarms.toMap()
            // Fail the SECOND insert, after DELETE and one successful insert inside Room's transaction.
            f.db.openHelper.writableDatabase.execSQL("CREATE TRIGGER fail_import BEFORE INSERT ON jobs WHEN NEW.id = 9000000001 BEGIN SELECT RAISE(ABORT, 'injected failure'); END")
            val token = f.token(listOf(f.incoming, f.incoming.copy(id = 9000000001)))
            val result = f.engine.commit(token) as ImportResult.Error
            assertEquals(BackupFailure.COMMIT, result.reason)
            assertFalse(result.remindersNeedRecovery)
            assertEquals(listOf(f.old), f.dao.snapshot())
            assertEquals(alarms, f.port.alarms)
            assertEquals(BackupFailure.INVALID_TOKEN, (f.engine.commit(token) as ImportResult.Error).reason)
        }
    }

    @Test fun postCommitFailureAndExceptionWarnAndRetryNeverReplaceAgain() = runBlocking {
        for (throws in listOf(false, true)) BackupTestFixture().use { f ->
            f.seed()
            val token = f.token()
            f.port.failSchedule = !throws
            f.port.throwSchedule = throws
            assertEquals(ImportResult.Success(1, true), f.engine.commit(token))
            assertEquals(listOf(f.incoming), f.dao.snapshot())
            assertEquals(BackupFailure.INVALID_TOKEN, (f.engine.commit(token) as ImportResult.Error).reason)
            f.dao.updatePayment(f.incoming.id, 123, 456)
            f.port.failSchedule = false
            f.port.throwSchedule = false
            assertFalse(f.engine.retryReminderRecovery().needsRecovery)
            assertEquals(123L, f.dao.getById(f.incoming.id)!!.dibayar)
            assertEquals(1, f.dao.snapshot().size)
            assertEquals(setOf(f.incoming.id), f.port.alarms.keys.map { it.jobId }.toSet())
        }
    }

    @Test fun cancelFailureAbortsBeforeReplacingData() = runBlocking {
        BackupTestFixture().use { f ->
            f.seed()
            f.port.failCancel = true
            assertTrue(f.engine.commit(f.token()) is ImportResult.Error)
            assertEquals(listOf(f.old), f.dao.snapshot())
        }
    }

    @Test fun concurrentMutationWaitsUntilImportAndRecoveryFinish() = runBlocking {
        BackupTestFixture().use { f ->
            f.seed()
            val token = f.token()
            f.port.entered = CompletableDeferred()
            f.port.release = CompletableDeferred()
            val commit = async(Dispatchers.Default) { f.engine.commit(token) }
            withTimeout(5000) { f.port.entered!!.await() }
            val started = CompletableDeferred<Unit>()
            val mutation = async(Dispatchers.Default) {
                started.complete(Unit)
                f.jobs.updatePayment(f.incoming.id, 123)
            }
            started.await()
            delay(100)
            assertFalse(mutation.isCompleted)
            f.port.release!!.complete(Unit)
            assertEquals(ImportResult.Success(1), commit.await())
            assertTrue(mutation.await() is PaymentUpdateResult.Success)
            assertEquals(123L, f.dao.getById(f.incoming.id)!!.dibayar)
        }
    }
    @Test fun validatedBytesStayFixedAndTokenIsSingleUse() = runBlocking {
        BackupTestFixture().use { f ->
            f.seed()
            val bytes = BackupSerializer().encode(BackupDocument("kontenin", 1, 0,
                listOf(f.incoming.toBackupJob()))).toByteArray()
            val token = (f.engine.validateSnapshot(bytes.inputStream()) as ImportValidationResult.Valid).token
            bytes.fill(0)
            assertEquals(ImportResult.Success(1), f.engine.commit(token))
            assertEquals(listOf(f.incoming), f.dao.snapshot())
            assertEquals(BackupFailure.INVALID_TOKEN, (f.engine.commit(token) as ImportResult.Error).reason)
        }
    }

    @Test fun rollbackRecoveryFailureIsReportedAndRetryUsesOldData() = runBlocking {
        BackupTestFixture().use { f ->
            f.seed()
            f.db.openHelper.writableDatabase.execSQL("CREATE TRIGGER fail_import BEFORE INSERT ON jobs BEGIN SELECT RAISE(ABORT, 'injected failure'); END")
            f.port.failSchedule = true
            val result = f.engine.commit(f.token()) as ImportResult.Error
            assertTrue(result.remindersNeedRecovery)
            assertEquals(listOf(f.old), f.dao.snapshot())
            f.port.failSchedule = false
            assertFalse(f.engine.retryReminderRecovery().needsRecovery)
            assertEquals(setOf(f.old.id), f.port.alarms.keys.map { it.jobId }.toSet())
        }
    }

    @Test fun hostCancellationDuringCommitStillFinishesDataAndAlarms() = runBlocking {
        BackupTestFixture().use { f ->
            f.seed()
            val token = f.token()
            f.port.entered = CompletableDeferred()
            f.port.release = CompletableDeferred()
            val commit = launch(Dispatchers.Default) { f.engine.commit(token) }
            withTimeout(5000) { f.port.entered!!.await() }
            commit.cancel()
            f.port.release!!.complete(Unit)
            withTimeout(5000) { commit.join() }
            assertEquals(listOf(f.incoming), f.dao.snapshot())
            assertEquals(setOf(f.incoming.id), f.port.alarms.keys.map { it.jobId }.toSet())
        }
    }

}
