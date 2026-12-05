package com.example.kontenin.ui.catalog

import android.app.Activity
import android.content.Intent
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import com.example.kontenin.R
import com.example.kontenin.contract.CatalogEvent
import com.example.kontenin.platform.CatalogResultContract
import com.example.kontenin.ui.components.KonteninPrimaryButton
import com.example.kontenin.ui.theme.KonteninTheme

/**
 * Fragment detail katalog acara (BE-12, BE-13).
 * Menerima argumen [ARG_CATALOG_ID], memasang ComposeView terikat lifecycle view,
 * dan menyediakan opsi "Gunakan acara ini" untuk mengembalikan pilihan ke pemanggil.
 */
class CatalogDetailFragment : Fragment() {

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val catalogId = arguments?.getString(ARG_CATALOG_ID)
        val event = FakeCatalogData.findById(catalogId)

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
            )
            setContent {
                KonteninTheme {
                    CatalogDetailScreen(
                        catalogId = catalogId.orEmpty(),
                        event = event,
                        onNavigateBack = {
                            parentFragmentManager.popBackStack()
                        },
                        onUseEventClick = { eventName ->
                            val catalogHost = activity as? CatalogActivity
                            if (catalogHost != null) {
                                catalogHost.selectCatalogEvent(eventName)
                            } else {
                                val intent = Intent().apply {
                                    putExtra(CatalogResultContract.EXTRA_SELECTED_EVENT_NAME, eventName)
                                }
                                requireActivity().setResult(Activity.RESULT_OK, intent)
                                requireActivity().finish()
                            }
                        },
                    )
                }
            }
        }
    }

    companion object {
        const val ARG_CATALOG_ID = "catalogId"

        fun newInstance(catalogId: String): CatalogDetailFragment {
            return CatalogDetailFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_CATALOG_ID, catalogId)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CatalogDetailScreen(
    catalogId: String,
    event: CatalogEvent?,
    onNavigateBack: () -> Unit,
    onUseEventClick: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = KonteninTheme.colorScheme
    val spacing = KonteninTheme.spacing
    val dimensions = KonteninTheme.dimensions
    val customType = KonteninTheme.customTypography

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.catalog_detail_title),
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
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(dimensions.screenMargin),
        ) {
            if (event != null) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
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
                            style = customType.sectionHeading,
                            color = colors.onSurface,
                        )
                        Spacer(modifier = Modifier.height(spacing.space1))
                        Text(
                            text = stringResource(R.string.catalog_id_label, event.id),
                            style = customType.caption,
                            color = colors.onSurfaceVariant,
                        )
                        Spacer(modifier = Modifier.height(spacing.space3))
                        Text(
                            text = event.description,
                            style = customType.body,
                            color = colors.onSurface,
                        )
                        if (onUseEventClick != null) {
                            Spacer(modifier = Modifier.height(spacing.space4))
                            KonteninPrimaryButton(
                                text = stringResource(R.string.action_use_event),
                                onClick = { onUseEventClick(event.name) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            } else {
                Text(
                    text = stringResource(R.string.catalog_not_found, catalogId),
                    style = customType.body,
                    color = colors.error,
                )
            }
        }
    }
}
