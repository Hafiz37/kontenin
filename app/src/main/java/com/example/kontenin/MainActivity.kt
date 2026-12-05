package com.example.kontenin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.example.kontenin.data.settings.SettingsStore
import com.example.kontenin.platform.ExternalActionHost
import com.example.kontenin.platform.PermissionCoordinator
import com.example.kontenin.ui.KonteninApp
import com.example.kontenin.ui.theme.KonteninTheme

class MainActivity : ComponentActivity() {

    internal val appContainer: AppContainer
        get() = (application as KonteninApplication).container

    private val settingsStore by lazy {
        SettingsStore(applicationContext)
    }

    private val permissionCoordinator by lazy {
        PermissionCoordinator(this, settingsStore)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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

        enableEdgeToEdge()
        setContent {
            KonteninTheme {
                KonteninApp(
                    appContainer,
                    permissionCoordinator
                )
            }
        }
    }
}
