package com.example.kontenin.backup

import com.example.kontenin.contract.BackupFailure
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/** Caller owns streams. Validation and wire format shared by the stream engine. */
class BackupSerializer {
    private val json = Json { ignoreUnknownKeys = false; isLenient = false; coerceInputValues = false }

    suspend fun read(input: InputStream, maxBytes: Long = BackupValidator.MAX_BYTES): BackupDocument =
        withContext(Dispatchers.IO) {
            require(maxBytes in 0..BackupValidator.MAX_BYTES)
            val bytes = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer, 0, minOf(buffer.size.toLong(), maxBytes + 1 - bytes.size()).toInt())
                if (count < 0) break
                if (count == 0) {
                    val one = input.read()
                    if (one < 0) break
                    bytes.write(one)
                } else bytes.write(buffer, 0, count)
                if (bytes.size() > maxBytes) BackupValidator.reject(BackupFailure.TOO_LARGE, "Cadangan melebihi batas baca $maxBytes byte (maksimal 10 MiB)")
            }
            val text = try {
                Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes.toByteArray())).toString()
            } catch (_: java.nio.charset.CharacterCodingException) {
                BackupValidator.reject(BackupFailure.INVALID_FORMAT, "File cadangan bukan UTF-8 yang valid")
            }
            decode(text)
        }

    suspend fun write(document: BackupDocument, output: OutputStream) = withContext(Dispatchers.IO) {
        val bytes = encode(document).toByteArray(Charsets.UTF_8)
        if (bytes.size > BackupValidator.MAX_BYTES) BackupValidator.reject(BackupFailure.TOO_LARGE, "Cadangan melebihi batas 10 MiB")
        output.write(bytes)
    }

    fun encode(document: BackupDocument): String {
        BackupValidator.validate(document)
        return json.encodeToString(document)
    }

    fun decode(text: String): BackupDocument {
        if (text.toByteArray(Charsets.UTF_8).size > BackupValidator.MAX_BYTES)
            BackupValidator.reject(BackupFailure.TOO_LARGE, "Cadangan melebihi batas 10 MiB")
        try {
            val root = json.parseToJsonElement(text) as? JsonObject ?: malformed()
            checkTypes(root, setOf("app"), setOf("schemaVersion", "exportedAt"))
            if (root["app"]?.jsonPrimitive?.content != "kontenin") malformed()
            if (root["schemaVersion"]?.jsonPrimitive?.intOrNull != 1)
                BackupValidator.reject(BackupFailure.UNSUPPORTED_SCHEMA, "Versi skema cadangan tidak didukung; hanya versi 1")
            val jobs = root["jobs"] as? JsonArray ?: malformed()
            if (jobs.size > BackupValidator.MAX_JOBS)
                BackupValidator.reject(BackupFailure.TOO_LARGE, "Cadangan melebihi batas 1000 job")
            jobs.forEach { element ->
                checkTypes(element as? JsonObject ?: malformed(),
                    setOf("namaPengantin1", "namaPengantin2", "acara", "alamat", "shareloc", "sumberJob", "catatan"),
                    setOf("id", "tanggal", "jamMulaiMenit", "durasiMenit", "fee", "dibayar", "createdAt", "updatedAt"))
            }
            return json.decodeFromJsonElement<BackupDocument>(root).also(BackupValidator::validate)
        } catch (_: SerializationException) { malformed() }
    }

    // kotlinx.serialization can accept quoted numerals; the wire format cannot.
    private fun checkTypes(obj: JsonObject, strings: Set<String>, numbers: Set<String>) {
        strings.forEach { key ->
            val value = obj[key] as? JsonPrimitive ?: malformed()
            if (!value.isString) malformed()
        }
        numbers.forEach { key ->
            val value = obj[key] as? JsonPrimitive ?: malformed()
            if (value.isString || !Regex("-?(0|[1-9][0-9]*)").matches(value.content) || value.longOrNull == null) malformed()
        }
    }

    private fun malformed(): Nothing = BackupValidator.reject(BackupFailure.INVALID_FORMAT, "File cadangan tidak valid: field hilang atau tipe/format salah")
}
