package com.example.kontenin.platform

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContract
import com.example.kontenin.ui.catalog.CatalogActivity

/**
 * Kontrak Activity Result untuk memilih acara dari CatalogActivity (BE-13).
 */
class CatalogResultContract : ActivityResultContract<Unit, String?>() {
    override fun createIntent(context: Context, input: Unit): Intent {
        return Intent(context, CatalogActivity::class.java)
    }

    override fun parseResult(resultCode: Int, intent: Intent?): String? {
        if (resultCode != Activity.RESULT_OK) return null
        return intent?.getStringExtra(EXTRA_SELECTED_EVENT_NAME)
    }

    companion object {
        const val EXTRA_SELECTED_EVENT_NAME = "extra_selected_event_name"
    }
}
