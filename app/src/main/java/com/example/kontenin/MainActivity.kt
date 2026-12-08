package com.example.kontenin

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.example.kontenin.data.settings.SettingsStore
import com.example.kontenin.data.settings.ThemeMode
import com.example.kontenin.platform.BackupDocumentCoordinator
import com.example.kontenin.platform.ExternalActionHost
import com.example.kontenin.platform.NotificationRouteHandler
import com.example.kontenin.platform.PermissionCoordinator
import com.example.kontenin.ui.KonteninApp
import com.example.kontenin.ui.theme.KonteninTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    internal val appContainer: AppContainer
        get() = (application as KonteninApplication).container

    private val settingsStore by lazy {
        SettingsStore(applicationContext)
    }

    private lateinit var permissionCoordinator: PermissionCoordinator

    private val notificationRouteHandler by lazy {
        NotificationRouteHandler(appContainer.jobGateway)
    }

    private lateinit var backupDocumentCoordinator: BackupDocumentCoordinator

    private var pendingJobId: Long? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        permissionCoordinator = PermissionCoordinator(this, settingsStore)
        backupDocumentCoordinator = BackupDocumentCoordinator(this)
        backupDocumentCoordinator.registerForActivityResult()

        val externalActionHost = ExternalActionHost { intent ->
            startActivity(intent)
        }
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                appContainer.attachExternalActionHost(externalActionHost)
            }

            override fun onStop(owner: LifecycleOwner) {
                appContainer.detachExternalActionHost(externalActionHost)
            }
        })

        handleNotificationIntent(intent)

        enableEdgeToEdge()
        setContent {
            val themeMode by settingsStore.themeModeFlow.collectAsState()
            val isDarkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            KonteninTheme(darkTheme = isDarkTheme) {
                KonteninApp(
                    appContainer,
                    permissionCoordinator,
                    backupDocumentCoordinator,
                    initialJobId = pendingJobId,
                    themeMode = themeMode,
                    onThemeModeChange = { settingsStore.setThemeMode(it) }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationIntent(intent)
    }

    private fun handleNotificationIntent(intent: Intent?) {
        if (intent == null) return
        
        lifecycleScope.launch {
            val jobId = notificationRouteHandler.extractJobId(intent)
            if (jobId != null) {
                pendingJobId = jobId
            }
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        backupDocumentCoordinator.unregister()
    }
}
