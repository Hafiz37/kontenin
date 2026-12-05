package com.example.kontenin.ui.catalog

import android.os.Bundle
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.fragment.app.commit
import com.example.kontenin.R

/**
 * Host katalog acara berbasis FragmentActivity (BE-12).
 *
 * Mengelola navigasi daftar-detail melalui FragmentManager dan back stack
 * tanpa menambahkan ulang fragment awal saat state dipulihkan.
 */
class CatalogActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_catalog)

        if (savedInstanceState == null) {
            supportFragmentManager.commit {
                setReorderingAllowed(true)
                add(
                    R.id.catalog_fragment_container,
                    CatalogListFragment.newInstance(),
                    TAG_CATALOG_LIST,
                )
            }
        }
    }

    fun openCatalogDetail(catalogId: String) {
        supportFragmentManager.commit {
            setReorderingAllowed(true)
            replace(
                R.id.catalog_fragment_container,
                CatalogDetailFragment.newInstance(catalogId),
                TAG_CATALOG_DETAIL,
            )
            addToBackStack(BACK_STACK_DETAIL)
        }
    }

    companion object {
        const val TAG_CATALOG_LIST = "catalog_list"
        const val TAG_CATALOG_DETAIL = "catalog_detail"
        const val BACK_STACK_DETAIL = "catalog_detail_stack"
    }
}
