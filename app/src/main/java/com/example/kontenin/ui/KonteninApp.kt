package com.example.kontenin.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.ui.Alignment
import com.example.kontenin.AppContainer
import com.example.kontenin.R
import com.example.kontenin.data.settings.ThemeMode
import com.example.kontenin.ui.theme.KonteninTheme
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
    initialJobId: Long? = null,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {},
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

    val isCurrentlyDark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        topBar = {
            Surface(
                color = KonteninTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.demo_data_notice),
                        style = KonteninTheme.typography.labelMedium,
                        color = KonteninTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = {
                            val next = if (isCurrentlyDark) ThemeMode.LIGHT else ThemeMode.DARK
                            onThemeModeChange(next)
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = if (isCurrentlyDark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = if (isCurrentlyDark) "Beralih ke Mode Terang" else "Beralih ke Mode Gelap",
                            tint = KonteninTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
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
            themeMode         = themeMode,
            onThemeModeChange = onThemeModeChange,
            modifier          = Modifier.padding(innerPadding),
        )
    }
}
