package com.example.kontenin.ui

import com.example.kontenin.AppContainer
import com.example.kontenin.R
import androidx.compose.material3.Text
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.kontenin.ui.components.MainBottomBar
import com.example.kontenin.ui.navigation.KonteninNavHost
import com.example.kontenin.ui.navigation.Routes
import kotlinx.coroutines.flow.firstOrNull
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.SnackbarDuration

@Composable
fun KonteninApp(
    appContainer: AppContainer,
    permissionHost: com.example.kontenin.contract.PermissionRequestHost = com.example.kontenin.contract.CancelledPermissionRequestHost,
    backupDocumentCoordinator: com.example.kontenin.platform.BackupDocumentCoordinator? = null,
    initialJobId: Long? = null
) {
    val navController       = rememberNavController()
    val snackbarHostState   = remember { SnackbarHostState() }
    val jobNotFoundMsg = stringResource(R.string.err_job_not_found)
    
    LaunchedEffect(initialJobId) {
        if (initialJobId != null) {
            val job = appContainer.jobGateway.observeJob(initialJobId).firstOrNull()
            if (job != null) {
                navController.navigate(Routes.JobDetail.createRoute(initialJobId))
            } else {
                snackbarHostState.showSnackbar(
                    message = jobNotFoundMsg,
                    duration = SnackbarDuration.Short
                )
            }
        }
    }

    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route

    val showBottomBar = !Routes.shouldHideBottomBar(currentRoute)

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            Text(
                text = stringResource(R.string.demo_data_notice),
                modifier = Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
            )
        },
        bottomBar = {
            if (showBottomBar) {
                MainBottomBar(
                    currentRoute = currentRoute,
                    onNavigate   = { route ->
                        navController.navigate(route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
        },
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState)
        },
    ) { innerPadding ->
        KonteninNavHost(
            appContainer      = appContainer,
            permissionHost = permissionHost,
            backupDocumentCoordinator = backupDocumentCoordinator,
            navController     = navController,
            snackbarHostState = snackbarHostState,
            modifier          = Modifier.padding(innerPadding),
        )
    }
}
