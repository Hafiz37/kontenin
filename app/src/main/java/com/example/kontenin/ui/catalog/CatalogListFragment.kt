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
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.height
import androidx.fragment.app.commit
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.initializer
import com.example.kontenin.R
import com.example.kontenin.contract.CatalogEvent
import com.example.kontenin.contract.CatalogFailure
import com.example.kontenin.presentation.catalog.CatalogListState
import com.example.kontenin.presentation.catalog.CatalogViewModel
import com.example.kontenin.ui.components.KonteninPrimaryButton
import com.example.kontenin.ui.theme.KonteninTheme

/**
 * Fragment daftar katalog acara (BE-12, BE-14).
 * Menggunakan CatalogViewModel dan HttpCatalogGateway dengan ComposeView terikat lifecycle view.
 * Mendukung loading, kosong, error, dan retry.
 */
class CatalogListFragment : Fragment() {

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
        return ComposeView(requireContext()).apply {
            setViewCompositionStrategy(
                ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed,
            )
            setContent {
                KonteninTheme {
                    val listState by viewModel.listState.collectAsStateWithLifecycle()
                    CatalogListScreen(
                        listState = listState,
                        onNavigateBack = {
                            requireActivity().onBackPressedDispatcher.onBackPressed()
                        },
                        onEventClick = ::navigateToDetail,
                        onRetry = { viewModel.loadList() },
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
    listState: CatalogListState,
    onNavigateBack: () -> Unit,
    onEventClick: (catalogId: String) -> Unit,
    onRetry: () -> Unit,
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
        when (listState) {
            is CatalogListState.Loading -> {
                CenteredContent {
                    Text(
                        text = stringResource(R.string.catalog_loading),
                        style = customType.body,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            is CatalogListState.Empty -> {
                CenteredContent {
                    Text(
                        text = stringResource(R.string.catalog_empty),
                        style = customType.body,
                        color = colors.onSurfaceVariant,
                    )
                }
            }
            is CatalogListState.Error -> {
                ErrorContent(
                    message = when (listState.failure) {
                        is CatalogFailure.Network -> stringResource(R.string.catalog_error_network)
                        is CatalogFailure.Timeout -> stringResource(R.string.catalog_error_timeout)
                        is CatalogFailure.Http -> stringResource(R.string.catalog_error_http, listState.failure.statusCode)
                        is CatalogFailure.InvalidResponse -> stringResource(R.string.catalog_error_invalid)
                    },
                    offlineMessage = stringResource(R.string.catalog_offline_manual_fallback),
                    onRetry = listState.retryAction,
                    modifier = Modifier.padding(innerPadding).fillMaxSize(),
                )
            }
            is CatalogListState.Success -> {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                    contentPadding = PaddingValues(dimensions.screenMargin),
                    verticalArrangement = Arrangement.spacedBy(dimensions.cardSpacing),
                ) {
                    items(listState.events, key = { it.id }) { event ->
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
    }
}

@Composable
private fun CenteredContent(content: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = androidx.compose.ui.Alignment.Center,
    ) {
        content()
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