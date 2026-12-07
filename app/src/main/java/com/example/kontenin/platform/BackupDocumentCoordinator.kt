package com.example.kontenin.platform

import android.app.Activity
import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.example.kontenin.contract.DocumentUri

class BackupDocumentCoordinator(
    private val activity: AppCompatActivity
) {
    private var createDocumentLauncher: ActivityResultLauncher<String>? = null
    private var openDocumentLauncher: ActivityResultLauncher<Array<String>>? = null
    
    private var onExportResultCallback: ((DocumentUri?) -> Unit)? = null
    private var onImportResultCallback: ((DocumentUri?) -> Unit)? = null

    fun registerForActivityResult() {
        createDocumentLauncher = activity.registerForActivityResult(
            ActivityResultContracts.CreateDocument("application/json")
        ) { uri ->
            val documentUri = uri?.let { 
                try {
                    activity.contentResolver.takePersistableUriPermission(
                        it,
                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                    DocumentUri(it.toString())
                } catch (e: Exception) {
                    null
                }
            }
            onExportResultCallback?.invoke(documentUri)
            onExportResultCallback = null
        }

        openDocumentLauncher = activity.registerForActivityResult(
            ActivityResultContracts.OpenDocument()
        ) { uri ->
            val documentUri = uri?.let {
                try {
                    activity.contentResolver.takePersistableUriPermission(
                        it,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                    DocumentUri(it.toString())
                } catch (e: Exception) {
                    null
                }
            }
            onImportResultCallback?.invoke(documentUri)
            onImportResultCallback = null
        }
    }

    fun launchCreateDocument(fileName: String, onResult: (DocumentUri?) -> Unit) {
        onExportResultCallback = onResult
        createDocumentLauncher?.launch(fileName)
    }

    fun launchOpenDocument(onResult: (DocumentUri?) -> Unit) {
        onImportResultCallback = onResult
        openDocumentLauncher?.launch(arrayOf("application/json", "application/*", "*/*"))
    }

    fun unregister() {
        createDocumentLauncher?.unregister()
        openDocumentLauncher?.unregister()
        createDocumentLauncher = null
        openDocumentLauncher = null
        onExportResultCallback = null
        onImportResultCallback = null
    }
}
