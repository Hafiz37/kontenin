package com.example.kontenin.contract

import com.example.kontenin.demo.*
import com.example.kontenin.util.FixedClock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class BackendFoundationTest {
    private val clock = FixedClock(Instant.parse("2026-10-01T00:00:00Z"))
    private fun source(id: String) = DocumentUri("content://demo.kontenin/$id")

    @Test fun `snapshot requires validation and is consumed once`() = runBlocking {
        val jobs = DemoJobGateway(clock)
        val backup = DemoBackupGateway(jobs, clock = clock)
        val original = jobs.getCurrentJobs().toList()
        assertEquals(BackupFailure.INVALID_TOKEN,
            (backup.confirmImport(ImportSnapshotToken("forged")) as ImportResult.Error).reason)
        assertEquals(original, jobs.getCurrentJobs())
        val validated = backup.validateImport(source(DemoBackupFixtures.FIXTURE_VALID_3_JOBS)) as ImportValidationResult.Valid
        assertEquals(original, jobs.getCurrentJobs())
        assertEquals(3, validated.jobCount)
        assertTrue(backup.confirmImport(validated.token) is ImportResult.Success)
        assertEquals(DemoBackupFixtures.valid3Jobs, jobs.getCurrentJobs())
        assertTrue(backup.confirmImport(validated.token) is ImportResult.Error)
    }

    @Test fun `discard failure and unknown URI preserve data`() = runBlocking {
        val jobs = DemoJobGateway(clock)
        val backup = DemoBackupGateway(jobs, clock = clock)
        val original = jobs.getCurrentJobs().toList()
        val valid = backup.validateImport(source(DemoBackupFixtures.FIXTURE_VALID_3_JOBS)) as ImportValidationResult.Valid
        backup.discardImport(valid.token)
        assertTrue(backup.confirmImport(valid.token) is ImportResult.Error)
        assertTrue(backup.validateImport(source("unknown")) is ImportValidationResult.Invalid)
        val fail = backup.validateImport(source(DemoBackupFixtures.FIXTURE_PROCESS_ERROR)) as ImportValidationResult.Valid
        assertEquals(BackupFailure.COMMIT, (backup.confirmImport(fail.token) as ImportResult.Error).reason)
        assertTrue(backup.confirmImport(fail.token) is ImportResult.Error)
        assertEquals(original, jobs.getCurrentJobs())
    }

    @Test fun `reminder identities isolate jobs and replace edits`() = runBlocking {
        val reminder = DemoReminderGateway(clock)
        val first = DemoBackupFixtures.valid3Jobs.first()
        val second = first.copy(id = first.id + 1)
        reminder.scheduleJobReminders(first)
        reminder.scheduleJobReminders(second)
        val edited = first.copy(jamMulaiMenit = 720)
        reminder.scheduleJobReminders(edited)
        assertEquals(2, reminder.scheduledJobs.size)
        assertEquals(edited, reminder.scheduledJobs[first.id])
        reminder.cancelJobReminders(first.id)
        assertEquals(mapOf(second.id to second), reminder.scheduledJobs)
    }

    @Test fun `document contract rejects file paths and accepts encoded content URI`() {
        for (invalid in listOf("/storage/emulated/0/a.json", "file:///tmp/a.json", "content:/a")) {
            assertTrue(runCatching { DocumentUri(invalid) }.isFailure)
        }
        assertEquals("content://provider/document/a%3Ab.json",
            DocumentUri("content://provider/document/a%3Ab.json").value)
    }
}
