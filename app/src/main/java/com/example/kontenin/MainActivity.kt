package com.example.kontenin

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.example.kontenin.platform.ExternalActionHost
import com.example.kontenin.ui.KonteninApp
import com.example.kontenin.ui.theme.KonteninTheme

class MainActivity : ComponentActivity() {

    internal val appContainer: AppContainer
        get() = (application as KonteninApplication).container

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

        val permissionHost = when (val reminder = appContainer.reminderGateway) {
            is com.example.kontenin.demo.DemoReminderGateway ->
                com.example.kontenin.demo.DemoPermissionRequestHost(reminder)
            else -> com.example.kontenin.contract.CancelledPermissionRequestHost
        }
        enableEdgeToEdge()
        setContent {
            KonteninTheme {
                KonteninApp(
                    appContainer,
                    permissionHost
                )
            }
        }
    }
}
