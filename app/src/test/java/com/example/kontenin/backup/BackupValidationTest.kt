package com.example.kontenin.backup

import com.example.kontenin.contract.BackupFailure
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.*
import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class BackupValidationTest {
    private val serializer = BackupSerializer()
    private val job = BackupJob(Long.MAX_VALUE, "Dewi", "Rizki", 20379, 600, 240,
        "Resepsi", "Jalan Merdeka\nYogyakarta", "", "Pribadi", Long.MAX_VALUE, 500000,
        "Tolong rekam sungkeman—terima kasih!\nSelamat berbahagia 🇮🇩", 1760000000000, 1760000000001)
    private val document = BackupDocument("kontenin", 1, 1760000000002, listOf(job))
    private fun rejects(reason: BackupFailure, block: () -> Unit): BackupValidationException {
        try { block(); fail("Expected rejection") } catch (e: BackupValidationException) {
            assertEquals(reason, e.reason)
            return e
        }
        error("unreachable")
    }
    private fun mutated(field: String, value: JsonElement?, nested: Boolean): String {
        val root = Json.parseToJsonElement(serializer.encode(document)).jsonObject.toMutableMap()
        val target = if (nested) root.getValue("jobs").jsonArray[0].jsonObject.toMutableMap() else root
        if (value == null) target.remove(field) else target[field] = value
        if (nested) root["jobs"] = JsonArray(listOf(JsonObject(target)))
        return JsonObject(root).toString()
    }

    @Test fun roundTripEveryFieldAndEmptyOptionals() = runBlocking {
        for (value in listOf(document, document.copy(jobs = listOf(job.copy(alamat = "", catatan = ""))), document.copy(jobs = emptyList()))) {
            val output = ByteArrayOutputStream()
            serializer.write(value, output)
            assertEquals(value, serializer.read(ByteArrayInputStream(output.toByteArray())))
        }
    }

    @Test fun everyFieldMustExistAndHaveCorrectNonNullType() {
        val root = Json.parseToJsonElement(serializer.encode(document)).jsonObject
        for ((nested, fields) in listOf(false to root, true to root.getValue("jobs").jsonArray[0].jsonObject)) {
            for ((key, value) in fields) {
                for (wrong in listOf(null, JsonNull, JsonPrimitive(true), JsonObject(emptyMap()))) {
                    rejects(BackupFailure.INVALID_FORMAT) { serializer.decode(mutated(key, wrong, nested)) }
                }
                val wrong = if (value is JsonPrimitive && value.isString) JsonPrimitive(123) else JsonPrimitive("123")
                rejects(BackupFailure.INVALID_FORMAT) { serializer.decode(mutated(key, wrong, nested)) }
            }
        }
    }

    @Test fun appAndUnsupportedSchemasAreRejected() {
        rejects(BackupFailure.INVALID_FORMAT) { serializer.decode(mutated("app", JsonPrimitive("other"), false)) }
        for (version in listOf(0, -1, 2)) rejects(BackupFailure.UNSUPPORTED_SCHEMA) {
            serializer.decode(mutated("schemaVersion", JsonPrimitive(version), false))
        }
    }

    @Test fun invalidJobRejectsEntireDocument() {
        val invalid = listOf(job.copy(id = 0), job.copy(id = -1), job.copy(dibayar = -1),
            job.copy(fee = -1), job.copy(fee = 100, dibayar = 101), job.copy(tanggal = Long.MAX_VALUE),
            job.copy(tanggal = Long.MIN_VALUE), job.copy(jamMulaiMenit = 1440), job.copy(jamMulaiMenit = -1),
            job.copy(durasiMenit = 0), job.copy(durasiMenit = 31), job.copy(durasiMenit = 1470),
            job.copy(namaPengantin1 = " "), job.copy(namaPengantin2 = "x".repeat(51)),
            job.copy(acara = ""), job.copy(sumberJob = "x".repeat(51)), job.copy(alamat = "x".repeat(301)),
            job.copy(catatan = "x".repeat(1001)), job.copy(shareloc = "ftp://invalid"))
        for (bad in invalid) {
            // Construct raw JSON so the import path, not just export validation, is exercised.
            val raw = Json.encodeToJsonElement(BackupDocument.serializer(), document.copy(jobs = listOf(job.copy(id = 1), bad)))
            rejects(BackupFailure.INVALID_JOB) { serializer.decode(raw.toString()) }
        }
        rejects(BackupFailure.INVALID_JOB) { serializer.decode(Json.encodeToJsonElement(BackupDocument.serializer(), document.copy(jobs = listOf(job, job))).toString()) }
    }

    @Test fun numericOverflowFractionsAndQuotedNumbersRejected() {
        for (field in listOf("id", "tanggal", "fee", "dibayar", "createdAt", "updatedAt", "jamMulaiMenit", "durasiMenit")) {
            for (raw in listOf("9223372036854775808", "1.5", "1e2", "\"1\"")) {
                rejects(BackupFailure.INVALID_FORMAT) { serializer.decode(mutated(field, Json.parseToJsonElement(raw), true)) }
            }
        }
        rejects(BackupFailure.INVALID_FORMAT) { serializer.decode(mutated("jamMulaiMenit", JsonPrimitive(2147483648L), true)) }
    }

    @Test fun jobCountBoundaryAndClearError() {
        val thousand = document.copy(jobs = (1L..1000L).map { job.copy(id = it) })
        assertEquals(thousand, serializer.decode(serializer.encode(thousand)))
        val raw = Json.encodeToJsonElement(BackupDocument.serializer(), thousand.copy(jobs = thousand.jobs + job)).toString()
        assertTrue(rejects(BackupFailure.TOO_LARGE) { serializer.decode(raw) }.message.contains("1000"))
    }

    @Test fun byteBoundaryReadsOnlyLimitPlusOneAndLeavesStreamOpen() = runBlocking {
        val raw = serializer.encode(document).toByteArray()
        val limit = BackupValidator.MAX_BYTES.toInt()
        val exact = raw + ByteArray(limit - raw.size) { 32 }
        assertEquals(document, serializer.read(ByteArrayInputStream(exact)))
        val source = object : ByteArrayInputStream(exact + byteArrayOf(32, 32, 32)) {
            var closed = false
            override fun close() { closed = true }
        }
        val error = rejects(BackupFailure.TOO_LARGE) { runBlocking { serializer.read(source) } }
        assertTrue(error.message.contains("10 MiB"))
        assertEquals(2, source.available())
        assertFalse(source.closed)
    }

    @Test fun validBusinessBoundariesAndRepresentableTimestamps() {
        val boundary = document.copy(exportedAt = Long.MIN_VALUE, jobs = listOf(job.copy(
            namaPengantin1 = "a".repeat(50), namaPengantin2 = "b".repeat(50),
            acara = "c".repeat(50), sumberJob = "d".repeat(50), alamat = "e".repeat(300),
            catatan = "f".repeat(1000), shareloc = "https://maps.example.test/lokasi",
            tanggal = -1, jamMulaiMenit = 1439, durasiMenit = 1440,
            fee = 0, dibayar = 0, createdAt = Long.MIN_VALUE, updatedAt = Long.MAX_VALUE)))
        assertEquals(boundary, serializer.decode(serializer.encode(boundary)))
        val minimum = document.copy(jobs = listOf(job.copy(jamMulaiMenit = 0, durasiMenit = 30, dibayar = job.fee)))
        assertEquals(minimum, serializer.decode(serializer.encode(minimum)))
    }

    @Test fun invalidExportWritesNothingAndIoFailuresPropagate() = runBlocking {
        val output = ByteArrayOutputStream()
        rejects(BackupFailure.INVALID_JOB) { runBlocking { serializer.write(document.copy(jobs = listOf(job.copy(id = 0))), output) } }
        assertEquals(0, output.size())
        val broken = object : java.io.InputStream() {
            override fun read(): Int = throw java.io.IOException("provider failed")
        }
        try { serializer.read(broken); fail("Expected IOException") }
        catch (e: java.io.IOException) { assertEquals("provider failed", e.message) }
    }

    @Test fun malformedJsonAndUtf8Rejected() {
        for (raw in listOf("", "null", "[]", "{}", serializer.encode(document) + " trailing")) {
            rejects(BackupFailure.INVALID_FORMAT) { serializer.decode(raw) }
        }
        rejects(BackupFailure.INVALID_FORMAT) { runBlocking { serializer.read(ByteArrayInputStream(byteArrayOf(0xc3.toByte(), 0x28))) } }
    }
}
