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
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import com.example.kontenin.R
import com.example.kontenin.contract.CatalogEvent
import com.example.kontenin.contract.CatalogFailure
import com.example.kontenin.platform.CatalogResultContract
import com.example.kontenin.presentation.catalog.CatalogDetailState
import com.example.kontenin.presentation.catalog.CatalogViewModel
import com.example.kontenin.ui.components.KonteninPrimaryButton
import com.example.kontenin.ui.theme.KonteninTheme

/**
 * Fragment detail katalog acara (BE-12, BE-13, BE-14).
 * Menerima argumen [ARG_CATALOG_ID], memasang ComposeView terikat lifecycle view,
 * menggunakan CatalogViewModel untuk memuat detail dari HttpCatalogGateway,
 * dan menyediakan opsi "Gunakan acara ini" untuk mengembalikan pilihan ke pemanggil.
 */
class CatalogDetailFragment : Fragment() {

    private val viewModel: CatalogViewModel by viewModels(
        ownerProducer = { requireActivity() },
        factoryProducer = {
            androidx.lifecycle.viewmodel.viewModelFactory {
                initializer { (requireActivity().applicationContext as com.example.kontenin.KonteninApplication).container.createCatalogViewModel() }
            }
        }
    )

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val catalogId = arguments?.getString(ARG_CATALOG_ID) ?: ""
        viewModel.loadDetail(catalogId)

        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
            )
            setContent {
                KonteninTheme {
                    val detailState by viewModel.detailState.collectAsStateWithLifecycle()
                    CatalogDetailScreen(
                        catalogId = catalogId,
                        detailState = detailState,
                        onNavigateBack = {
                            viewModel.clearDetail()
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
                        onRetry = { viewModel.retryDetail() },
                    )
                }
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        viewModel.clearDetail()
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
    detailState: CatalogDetailState?,
    onNavigateBack: () -> Unit,
    onUseEventClick: ((String) -> Unit)? = null,
    onRetry: () -> Unit,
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
            when (detailState) {
                null, CatalogDetailState.Loading -> {
                    androidx.compose.foundation.layout.Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = androidx.compose.ui.Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(R.string.catalog_loading),
                            style = customType.body,
                            color = colors.onSurfaceVariant,
                        )
                    }
                }
                is CatalogDetailState.Error -> {
                    ErrorContent(
                        message = when (detailState.failure) {
                            is CatalogFailure.Network -> stringResource(R.string.catalog_error_network)
                            is CatalogFailure.Timeout -> stringResource(R.string.catalog_error_timeout)
                            is CatalogFailure.Http -> stringResource(R.string.catalog_error_http, detailState.failure.statusCode)
                            is CatalogFailure.InvalidResponse -> stringResource(R.string.catalog_error_invalid)
                        },
                        offlineMessage = stringResource(R.string.catalog_offline_manual_fallback),
                        onRetry = detailState.retryAction,
                        modifier = Modifier.padding(innerPadding).fillMaxSize(),
                    )
                }
                is CatalogDetailState.Success -> {
                    val event = detailState.event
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
                }
            }
        }
    }
}

@Composable
private fun ErrorContent(
    message: String,
    offlineMessage: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = KonteninTheme.colorScheme
    val spacing = KonteninTheme.spacing
    val customType = KonteninTheme.customTypography
    val dimensions = KonteninTheme.dimensions

    androidx.compose.foundation.layout.Column(
        modifier = modifier,
        horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        Text(
            text = message,
            style = customType.body,
            color = colors.error,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(spacing.space2))
        Text(
            text = offlineMessage,
            style = customType.bodySmall,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(spacing.space3))
        KonteninPrimaryButton(
            text = stringResource(R.string.action_retry),
            onClick = onRetry,
        )
    }
}