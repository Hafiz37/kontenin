package com.example.kontenin.presentation.jobdetail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.kontenin.contract.DeleteResult
import com.example.kontenin.contract.ExternalActionGateway
import com.example.kontenin.contract.JobGateway
import com.example.kontenin.contract.OpenMapsResult
import com.example.kontenin.contract.PaymentUpdateResult
import com.example.kontenin.model.Job
import com.example.kontenin.presentation.PaymentValidator
import com.example.kontenin.presentation.toDisplay
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * ViewModel untuk Layar Detail Job (FE-13 & FE-14).
 *
 * Mengelola pemuatan detail data job, pembukaan Maps, dialog konfirmasi hapus,
 * serta aksi pelunasan instan ("Tandai Lunas") dan perubahan total pembayaran ("Ubah Pembayaran").
 */
class JobDetailViewModel(
    private val jobGateway: JobGateway,
    private val externalActionGateway: ExternalActionGateway,
    private val jobMutationCoordinator: com.example.kontenin.domain.JobMutationCoordinator,
    val jobId: Long,
    private val dispatcher: CoroutineDispatcher = Dispatchers.Main,
) : ViewModel() {

    private val _uiState = MutableStateFlow(JobDetailUiState())
    val uiState: StateFlow<JobDetailUiState> = _uiState.asStateFlow()

    private val brokenLinks = mutableSetOf<String>()
    private var lastPaymentAction: (() -> Unit)? = null

    init {
        observeJob()
    }

    private fun observeJob() {
        viewModelScope.launch(dispatcher) {
            jobGateway.observeJob(jobId).collect { job ->
                if (job == null) {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            job = null,
                            jobDisplay = null,
                            isJobNotFound = true,
                            isMarkPaidVisible = false,
                            userMessage = "Job tidak ditemukan",
                        )
                    }
                } else {
                    val isLinkValid = isSharelocValid(job.shareloc)
                    val isVisible = isLinkValid && !brokenLinks.contains(job.shareloc.trim())
                    val markPaidVisible = PaymentValidator.isMarkPaidVisible(job.fee, job.dibayar)

                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            job = job,
                            jobDisplay = job.toDisplay(),
                            isJobNotFound = false,
                            isMapsButtonVisible = isVisible,
                            isMarkPaidVisible = markPaidVisible,
                        )
                    }
                }
            }
        }
    }

    private fun isSharelocValid(shareloc: String): Boolean {
        val trimmed = shareloc.trim()
        return trimmed.isNotBlank() && (
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true)
        )
    }

    fun onOpenMaps() {
        val currentJob = _uiState.value.job ?: return
        val trimmedLink = currentJob.shareloc.trim()

        if (!isSharelocValid(trimmedLink)) {
            brokenLinks.add(trimmedLink)
            _uiState.update { it.copy(isMapsButtonVisible = false) }
            return
        }

        viewModelScope.launch(dispatcher) {
            when (val result = externalActionGateway.openMaps(trimmedLink)) {
                is OpenMapsResult.Success -> {
                    // Berhasil merekam event buka maps demo
                }
                is OpenMapsResult.Error -> {
                    // DESIGN D-11: sembunyikan tombol untuk nilai link tersebut
                    brokenLinks.add(trimmedLink)
                    _uiState.update {
                        it.copy(
                            isMapsButtonVisible = false,
                            userMessage = result.message.ifBlank { "Tidak ada aplikasi untuk membuka link ini" },
                        )
                    }
                }
            }
        }
    }

    // ── Payment Actions (FE-14) ────────────────────────────────────────────────

    fun onMarkPaidClick() {
        if (_uiState.value.isUpdatingPayment) return
        val job = _uiState.value.job ?: return
        if (job.fee <= 0L || job.dibayar >= job.fee) return

        viewModelScope.launch(dispatcher) {
            _uiState.update { it.copy(isUpdatingPayment = true) }
            val result = jobMutationCoordinator.updatePaymentWithReminderResult(jobId, job.fee).result
            _uiState.update { it.copy(isUpdatingPayment = false) }

            when (result) {
                is PaymentUpdateResult.Success -> {
                    lastPaymentAction = null
                    // Data reaktif terupdate via observeJob
                }
                is PaymentUpdateResult.Error -> {
                    lastPaymentAction = { onMarkPaidClick() }
                    _uiState.update {
                        it.copy(
                            userMessage = result.message.ifBlank { "Gagal memperbarui pembayaran" },
                            snackbarActionLabel = "Coba lagi",
                        )
                    }
                }
            }
        }
    }

    fun onEditPaymentClick() {
        val job = _uiState.value.job ?: return
        _uiState.update {
            it.copy(
                showPaymentDialog = true,
                paymentDraftText = job.dibayar.toString(),
                paymentDraftErrorResId = null,
            )
        }
    }

    fun onPaymentDraftChange(newValue: String) {
        val job = _uiState.value.job ?: return
        val error = PaymentValidator.validateDibayarText(newValue, job.fee)
        _uiState.update {
            it.copy(
                paymentDraftText = newValue,
                paymentDraftErrorResId = error?.messageResId,
            )
        }
    }

    fun onPaymentDialogDismiss() {
        _uiState.update {
            it.copy(
                showPaymentDialog = false,
                paymentDraftText = "",
                paymentDraftErrorResId = null,
            )
        }
    }

    fun onPaymentDialogConfirm() {
        if (_uiState.value.isUpdatingPayment) return
        val job = _uiState.value.job ?: return

        val error = PaymentValidator.validateDibayarText(_uiState.value.paymentDraftText, job.fee)
        if (error != null) {
            _uiState.update { it.copy(paymentDraftErrorResId = error.messageResId) }
            return
        }

        val newDibayar = PaymentValidator.parseDibayar(_uiState.value.paymentDraftText) ?: 0L

        viewModelScope.launch(dispatcher) {
            _uiState.update { it.copy(isUpdatingPayment = true) }
            val outcome = jobMutationCoordinator.updatePaymentWithReminderResult(jobId, newDibayar)
            _uiState.update { it.copy(isUpdatingPayment = false) }

            when (outcome.result) {
                is PaymentUpdateResult.Success -> {
                    lastPaymentAction = null
                    _uiState.update {
                        it.copy(
                            showPaymentDialog = false,
                            paymentDraftText = "",
                            paymentDraftErrorResId = null,
                        )
                    }
                }
                is PaymentUpdateResult.Error -> {
                    lastPaymentAction = { onPaymentDialogConfirm() }
                    _uiState.update {
                        it.copy(
                            userMessage = outcome.result.message.ifBlank { "Gagal memperbarui pembayaran" },
                            snackbarActionLabel = "Coba lagi",
                        )
                    }
                }
            }
        }
    }

    // ── Delete Actions (FE-13) ─────────────────────────────────────────────────

    fun onDeleteClick() {
        _uiState.update { it.copy(showDeleteDialog = true) }
    }

    fun onDeleteDismiss() {
        _uiState.update { it.copy(showDeleteDialog = false) }
    }

    fun onDeleteConfirm() {
        if (_uiState.value.isDeleting || _uiState.value.isDeleted) return
        viewModelScope.launch(dispatcher) {
            _uiState.update { it.copy(isDeleting = true) }
            val outcome = jobMutationCoordinator.deleteJobWithReminderResult(jobId)
            _uiState.update { it.copy(isDeleting = false, showDeleteDialog = false) }

            when (outcome.result) {
                is DeleteResult.Success -> {
                    _uiState.update { it.copy(isDeleted = true) }
                }
                is DeleteResult.Error -> {
                    _uiState.update {
                        it.copy(
                            userMessage = outcome.result.message.ifBlank { "Gagal menghapus job" },
                        )
                    }
                }
            }
        }
    }

    fun retryLastAction() {
        lastPaymentAction?.invoke()
    }

    fun onUserMessageConsumed() {
        _uiState.update { it.copy(userMessage = null, snackbarActionLabel = null) }
    }
}
