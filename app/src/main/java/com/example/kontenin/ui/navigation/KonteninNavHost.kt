package com.example.kontenin.ui.navigation

import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.example.kontenin.AppContainer
import com.example.kontenin.ui.screens.home.HomeScreen
import com.example.kontenin.ui.screens.jobdetail.JobDetailScreen
import com.example.kontenin.ui.screens.jobform.JobFormScreen
import com.example.kontenin.ui.screens.recap.RecapScreen
import com.example.kontenin.ui.screens.settings.SettingsScreen
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * NavHost Kontenin — mendaftarkan seluruh destinasi dan memetakan
 * argument navigasi ke masing-masing layar (FE-05).
 *
 * Alur navigasi:
 *   Home ──► JobDetail ──► JobForm (edit / duplicate)
 *   Home ──► JobForm   (add)
 *   Bottom bar: Home ↔ Recap ↔ Settings
 *   
 * Diupdate di FE-07 untuk menyediakan HomeViewModel dari AppContainer.
 */
@Composable
fun KonteninNavHost(
    navController: NavHostController,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    appContainer: AppContainer,
    permissionHost: com.example.kontenin.contract.PermissionRequestHost = com.example.kontenin.contract.CancelledPermissionRequestHost,
    backupDocumentCoordinator: com.example.kontenin.platform.BackupDocumentCoordinator? = null,
    themeMode: com.example.kontenin.data.settings.ThemeMode = com.example.kontenin.data.settings.ThemeMode.SYSTEM,
    onThemeModeChange: (com.example.kontenin.data.settings.ThemeMode) -> Unit = {},
) {
    val jobNotFoundMsg = stringResource(com.example.kontenin.R.string.err_job_not_found)
    val remindersSkippedMsg = stringResource(com.example.kontenin.R.string.snackbar_reminders_skipped)

    // This host survives form/detail navigation, so a successful write can leave
    // the screen while its reminder warning and recovery action remain visible.
    androidx.compose.runtime.LaunchedEffect(appContainer) {
        appContainer.jobMutationCoordinator.needsRecovery.collectLatest { needed ->
            if (needed) {
                do {
                    val action = snackbarHostState.showSnackbar(
                        message = "Data tersimpan, tetapi pengingat belum tersinkron.",
                        actionLabel = "Pulihkan",
                        withDismissAction = true,
                        duration = androidx.compose.material3.SnackbarDuration.Indefinite
                    )
                    if (action != androidx.compose.material3.SnackbarResult.ActionPerformed) break
                    val result = appContainer.reminderRecovery.recover(com.example.kontenin.contract.RecoveryReason.RETRY)
                } while (result.needsRecovery)
            }
        }
    }

    NavHost(
        navController = navController,
        startDestination = Routes.Home.route,
        modifier = modifier,
    ) {

        // ── Destinasi utama ───────────────────────────────────────────────────

        composable(route = Routes.Home.route) {
            // FE-07: Create HomeViewModel per navigation entry
            val homeViewModel = remember { appContainer.createHomeViewModel() }
            
            HomeScreen(
                viewModel = homeViewModel,
                snackbarHostState = snackbarHostState,
                onNavigateToJobDetail = { jobId ->
                    navController.navigate(Routes.JobDetail.createRoute(jobId))
                },
                onNavigateToAddJob = {
                    navController.navigate(
                        Routes.JobForm.createRoute(Routes.MODE_ADD)
                    )
                },
            )
        }

        composable(route = Routes.Recap.route) {
            val viewModel = androidx.lifecycle.viewmodel.compose.viewModel<com.example.kontenin.presentation.recap.RecapViewModel>(
                factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        return appContainer.createRecapViewModel() as T
                    }
                }
            )
            RecapScreen(
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onNavigateToDetail = { id ->
                    navController.navigate(Routes.JobDetail.createRoute(id))
                },
            )
        }

        composable(route = Routes.Settings.route) {
            val viewModel = androidx.lifecycle.viewmodel.compose.viewModel<com.example.kontenin.presentation.settings.SettingsViewModel>(
                factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        return appContainer.createSettingsViewModel() as T
                    }
                }
            )
            val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
            
            androidx.compose.runtime.LaunchedEffect(viewModel, backupDocumentCoordinator) {
                backupDocumentCoordinator?.let {
                    viewModel.backupController.attachDocumentCoordinator(it)
                }
            }
            
            SettingsScreen(
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                onSimulateNotificationTap = { targetJobId ->
                    coroutineScope.launch {
                        val job = appContainer.jobGateway.observeJob(targetJobId).firstOrNull()
                        if (job != null) {
                            navController.navigate(Routes.JobDetail.createRoute(targetJobId))
                        } else {
                            navController.navigate(Routes.Home.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                            snackbarHostState.showSnackbar(
                                message = jobNotFoundMsg,
                                duration = androidx.compose.material3.SnackbarDuration.Short
                            )
                        }
                    }
                }
            )
        }

        // ── Destinasi turunan ─────────────────────────────────────────────────

        composable(
            route = Routes.JobDetail.route,
            arguments = listOf(
                navArgument(Routes.ARG_JOB_ID) { type = NavType.LongType },
            ),
        ) { backStackEntry ->
            val jobId = backStackEntry.arguments?.getLong(Routes.ARG_JOB_ID) ?: -1L
            val viewModel = androidx.lifecycle.viewmodel.compose.viewModel<com.example.kontenin.presentation.jobdetail.JobDetailViewModel>(
                factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        return appContainer.createJobDetailViewModel(jobId = jobId) as T
                    }
                }
            )
            JobDetailScreen(
                viewModel = viewModel,
                snackbarHostState = snackbarHostState,
                onNavigateBack = { navController.popBackStack() },
                onNavigateToEdit = { id ->
                    navController.navigate(Routes.JobForm.createRoute(Routes.MODE_EDIT, id))
                },
                onNavigateToDuplicate = { id ->
                    navController.navigate(Routes.JobForm.createRoute(Routes.MODE_DUPLICATE, id))
                },
                onNavigateToHome = {
                    navController.navigate(Routes.Home.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
            )
        }

        composable(
            route = Routes.JobForm.route,
            arguments = listOf(
                navArgument(Routes.ARG_MODE) {
                    type = NavType.StringType
                    defaultValue = Routes.MODE_ADD
                },
                navArgument(Routes.ARG_JOB_ID) {
                    type = NavType.LongType
                    defaultValue = Routes.DEFAULT_JOB_ID
                },
            ),
        ) { backStackEntry ->
            val mode  = backStackEntry.arguments?.getString(Routes.ARG_MODE)  ?: Routes.MODE_ADD
            val jobId = backStackEntry.arguments?.getLong(Routes.ARG_JOB_ID)  ?: Routes.DEFAULT_JOB_ID
            
            // FE-08: Create JobFormViewModel dengan SavedStateHandle
            val viewModel = androidx.lifecycle.viewmodel.compose.viewModel<com.example.kontenin.presentation.jobform.JobFormViewModel>(
                factory = object : androidx.lifecycle.ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T {
                        return appContainer.createJobFormViewModel(
                            savedStateHandle = backStackEntry.savedStateHandle,
                            jobId = jobId,
                            mode = mode
                        ) as T
                    }
                }
            )
            val coroutineScope = androidx.compose.runtime.rememberCoroutineScope()
            
            JobFormScreen(
                permissionHost = permissionHost,
                viewModel = viewModel,
                onNavigateBack = { navController.popBackStack() },
                onSaved = { hasSkippedReminders ->
                    if (hasSkippedReminders) {
                        coroutineScope.launch {
                            snackbarHostState.showSnackbar(
                                message = remindersSkippedMsg,
                                duration = androidx.compose.material3.SnackbarDuration.Short
                            )
                        }
                    }
                }
            )
        }
    }
}
