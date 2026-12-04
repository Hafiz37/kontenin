package com.example.kontenin.data

import com.example.kontenin.contract.ConflictCheckResult
import com.example.kontenin.contract.DeleteResult
import com.example.kontenin.contract.JobGateway
import com.example.kontenin.contract.JobResult
import com.example.kontenin.contract.PaymentUpdateResult
import com.example.kontenin.data.local.JobDao
import com.example.kontenin.data.local.JobEntity
import com.example.kontenin.data.local.toModel
import com.example.kontenin.domain.ConflictRules
import com.example.kontenin.presentation.PaymentValidator
import com.example.kontenin.model.Job
import com.example.kontenin.model.JobDraft
import com.example.kontenin.util.AppClock
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

class RoomJobGateway(
    private val dao: JobDao,
    private val clock: AppClock
) : JobGateway {

    override fun observeAllJobs(): Flow<List<Job>> =
        dao.observeAll().map { entities ->
            entities.map { it.toModel() }
                .sortedByDescending { it.tanggal }
        }

    override fun observeJob(id: Long): Flow<Job?> =
        dao.observeById(id).map { it?.toModel() }
            .distinctUntilChanged()

    override suspend fun saveJob(draft: JobDraft): JobResult =
        dao.mutationGate.withLock { saveJobLocked(draft) }

    private suspend fun saveJobLocked(draft: JobDraft): JobResult {
        val validationError = validateDraft(draft)
        if (validationError != null) {
            return JobResult.Error(validationError)
        }

        val existing = dao.findIdentical(
            namaPengantin1 = draft.namaPengantin1,
            namaPengantin2 = draft.namaPengantin2,
            tanggal = draft.tanggal!!,
            jamMulaiMenit = draft.jamMulaiMenit!!,
            durasiMenit = draft.durasiMenit!!,
            acara = draft.acara,
            alamat = draft.alamat,
            shareloc = draft.shareloc,
            sumberJob = draft.sumberJob,
            fee = draft.fee!!,
            dibayar = draft.dibayar ?: 0L,
            catatan = draft.catatan
        )
        if (existing != null) {
            return JobResult.Success(existing.toModel())
        }

        val now = clock.nowEpochMillis()
        val entity = JobEntity(
            id = 0L,
            namaPengantin1 = draft.namaPengantin1,
            namaPengantin2 = draft.namaPengantin2,
            tanggal = draft.tanggal!!,
            jamMulaiMenit = draft.jamMulaiMenit!!,
            durasiMenit = draft.durasiMenit!!,
            acara = draft.acara,
            alamat = draft.alamat,
            shareloc = draft.shareloc,
            sumberJob = draft.sumberJob,
            fee = draft.fee!!,
            dibayar = draft.dibayar ?: 0L,
            catatan = draft.catatan,
            createdAt = now,
            updatedAt = now
        )

        return try {
            val id = dao.insert(entity)
            val saved = dao.getById(id)
            if (saved != null) {
                JobResult.Success(saved.toModel())
            } else {
                JobResult.Error("Gagal menyimpan job: data tidak ditemukan setelah insert")
            }
        } catch (e: Exception) {
            JobResult.Error("Gagal menyimpan job: ${e.message ?: "Error tidak diketahui"}")
        }
    }

    override suspend fun updateJob(id: Long, draft: JobDraft): JobResult =
        dao.mutationGate.withLock { updateJobLocked(id, draft) }

    private suspend fun updateJobLocked(id: Long, draft: JobDraft): JobResult {
        val validationError = validateDraft(draft)
        if (validationError != null) {
            return JobResult.Error(validationError)
        }

        val existing = dao.getById(id)
            ?: return JobResult.Error("Job tidak ditemukan")

        val now = clock.nowEpochMillis()
        val updatedAt = if (now > existing.updatedAt) now else existing.updatedAt + 1

        val updatedEntity = JobEntity(
            id = id,
            namaPengantin1 = draft.namaPengantin1,
            namaPengantin2 = draft.namaPengantin2,
            tanggal = draft.tanggal!!,
            jamMulaiMenit = draft.jamMulaiMenit!!,
            durasiMenit = draft.durasiMenit!!,
            acara = draft.acara,
            alamat = draft.alamat,
            shareloc = draft.shareloc,
            sumberJob = draft.sumberJob,
            fee = draft.fee!!,
            dibayar = draft.dibayar ?: existing.dibayar,
            catatan = draft.catatan,
            createdAt = existing.createdAt,
            updatedAt = updatedAt
        )

        return try {
            val rowsAffected = dao.updateFields(
                id = id,
                namaPengantin1 = updatedEntity.namaPengantin1,
                namaPengantin2 = updatedEntity.namaPengantin2,
                tanggal = updatedEntity.tanggal,
                jamMulaiMenit = updatedEntity.jamMulaiMenit,
                durasiMenit = updatedEntity.durasiMenit,
                acara = updatedEntity.acara,
                alamat = updatedEntity.alamat,
                shareloc = updatedEntity.shareloc,
                sumberJob = updatedEntity.sumberJob,
                fee = updatedEntity.fee,
                dibayar = updatedEntity.dibayar,
                catatan = updatedEntity.catatan,
                updatedAt = updatedEntity.updatedAt
            )
            if (rowsAffected > 0) {
                val updated = dao.getById(id)
                if (updated != null) {
                    JobResult.Success(updated.toModel())
                } else {
                    JobResult.Error("Job tidak ditemukan setelah update")
                }
            } else {
                JobResult.Error("Job tidak ditemukan")
            }
        } catch (e: Exception) {
            JobResult.Error("Gagal memperbarui job: ${e.message ?: "Error tidak diketahui"}")
        }
    }

    override suspend fun deleteJob(id: Long): DeleteResult =
        dao.mutationGate.withLock { deleteJobLocked(id) }

    private suspend fun deleteJobLocked(id: Long): DeleteResult {
        return try {
            val rowsAffected = dao.delete(id)
            if (rowsAffected > 0) {
                DeleteResult.Success
            } else {
                DeleteResult.Error("Job tidak ditemukan")
            }
        } catch (e: Exception) {
            DeleteResult.Error("Gagal menghapus job: ${e.message ?: "Error tidak diketahui"}")
        }
    }

    override suspend fun updatePayment(id: Long, dibayar: Long): PaymentUpdateResult =
        dao.mutationGate.withLock { updatePaymentLocked(id, dibayar) }

    private suspend fun updatePaymentLocked(id: Long, dibayar: Long): PaymentUpdateResult {
        val existing = dao.getById(id)
            ?: return PaymentUpdateResult.Error("Job tidak ditemukan")

        if (PaymentValidator.validateDibayar(dibayar, existing.fee) != null) {
            return PaymentUpdateResult.Error("Jumlah dibayar tidak boleh melebihi fee")
        }

        val updatedAt = clock.nowEpochMillis()

        return try {
            val rowsAffected = dao.updatePayment(id, dibayar, updatedAt)
            if (rowsAffected > 0) {
                val updated = dao.getById(id)
                if (updated != null) {
                    PaymentUpdateResult.Success(updated.toModel())
                } else {
                    PaymentUpdateResult.Error("Job tidak ditemukan setelah update pembayaran")
                }
            } else {
                PaymentUpdateResult.Error("Job tidak ditemukan")
            }
        } catch (e: Exception) {
            PaymentUpdateResult.Error("Gagal memperbarui pembayaran: ${e.message ?: "Error tidak diketahui"}")
        }
    }

    override suspend fun checkConflict(
        tanggal: Long,
        jamMulaiMenit: Int,
        durasiMenit: Int,
        excludeId: Long?
    ): ConflictCheckResult {
        val candidates = dao.findConflictCandidates(tanggal - 1, tanggal + 1).map { it.toModel() }
        val conflicts = ConflictRules.findConflicts(tanggal, jamMulaiMenit, durasiMenit, candidates, excludeId)

        return if (conflicts.isEmpty()) {
            ConflictCheckResult.NoConflict
        } else {
            ConflictCheckResult.HasConflict(conflicts)
        }
    }

    private fun validateDraft(draft: JobDraft): String? {
        if (draft.tanggal == null) return "Tanggal harus diisi"
        if (draft.fee == null) return "Fee harus diisi"
        if (draft.jamMulaiMenit == null) return "Jam mulai harus diisi"
        if (draft.durasiMenit == null) return "Durasi harus diisi"
        if (draft.fee!! < 0) return "Fee tidak boleh negatif"
        if (draft.dibayar != null && draft.dibayar!! < 0) return "Dibayar tidak boleh negatif"
        if (draft.dibayar != null && draft.dibayar!! > draft.fee!!) {
            return "Jumlah dibayar tidak boleh melebihi fee"
        }
        if (draft.jamMulaiMenit!! < 0 || draft.jamMulaiMenit!! >= 24 * 60) {
            return "Jam mulai tidak valid (0-1439 menit)"
        }
        if (draft.durasiMenit!! <= 0) return "Durasi harus lebih dari 0"
        return null
    }
}
