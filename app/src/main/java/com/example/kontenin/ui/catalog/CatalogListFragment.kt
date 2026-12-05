package com.example.kontenin.ui.catalog

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import androidx.fragment.app.commit
import com.example.kontenin.R
import com.example.kontenin.contract.CatalogEvent
import com.example.kontenin.ui.theme.KonteninTheme

internal object FakeCatalogData {
    val events: List<CatalogEvent> = listOf(
        CatalogEvent(
            id = "akad",
            name = "Akad",
            description = "Pelaksanaan akad nikah.",
        ),
        CatalogEvent(
            id = "resepsi",
            name = "Resepsi",
            description = "Perayaan dan penerimaan tamu pernikahan.",
        ),
        CatalogEvent(
            id = "lamaran",
            name = "Lamaran",
            description = "Pertemuan keluarga untuk prosesi lamaran.",
        ),
    )

    fun findById(id: String?): CatalogEvent? = events.firstOrNull { it.id == id }
}

/**
 * Fragment daftar katalog acara (BE-12).
 * Menggunakan data fake untuk tahap ini dengan ComposeView terikat lifecycle view.
 */
class CatalogListFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
            )
            setContent {
                KonteninTheme {
                    CatalogListScreen(
                        events = FakeCatalogData.events,
                        onNavigateBack = {
                            requireActivity().onBackPressedDispatcher.onBackPressed()
                        },
                        onEventClick = ::navigateToDetail,
                    )
                }
            }
        }
    }

    private fun navigateToDetail(catalogId: String) {
        val host = activity as? CatalogActivity
        if (host != null) {
            host.openCatalogDetail(catalogId)
        } else {
            parentFragmentManager.commit {
                setReorderingAllowed(true)
                replace(
                    R.id.catalog_fragment_container,
                    CatalogDetailFragment.newInstance(catalogId),
                    CatalogActivity.TAG_CATALOG_DETAIL,
                )
                addToBackStack(CatalogActivity.BACK_STACK_DETAIL)
            }
        }
    }

    companion object {
        fun newInstance(): CatalogListFragment = CatalogListFragment()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogListScreen(
    events: List<CatalogEvent>,
    onNavigateBack: () -> Unit,
    onEventClick: (catalogId: String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KonteninTheme.colorScheme
    val spacing = KonteninTheme.spacing
    val customType = KonteninTheme.customTypography
    val dimensions = KonteninTheme.dimensions

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.catalog_list_title),
                        style = customType.screenTitle,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = colors.background,
                    titleContentColor = colors.onSurface,
                    navigationIconContentColor = colors.onSurface,
                ),
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(dimensions.screenMargin),
            verticalArrangement = Arrangement.spacedBy(dimensions.cardSpacing),
        ) {
            items(events, key = { it.id }) { event ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = dimensions.minTouchTarget)
                        .clickable(role = Role.Button) { onEventClick(event.id) },
                    shape = KonteninTheme.shapes.medium,
                    color = colors.surface,
                    border = BorderStroke(1.dp, colors.outlineVariant),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(dimensions.cardPadding),
                    ) {
                        Text(
                            text = event.name,
                            style = customType.cardTitle,
                            color = colors.onSurface,
                        )
                        Spacer(modifier = Modifier.height(spacing.space1))
                        Text(
                            text = event.description,
                            style = customType.bodySmall,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}
