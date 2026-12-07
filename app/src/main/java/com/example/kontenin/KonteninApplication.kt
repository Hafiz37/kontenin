package com.example.kontenin

import android.app.Application
import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.example.kontenin.contract.RecoveryReason
import com.example.kontenin.demo.DemoAppFactory
import com.example.kontenin.util.SystemClock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** One graph per process. Room will be constructed here once in BE-02/03, not in Activities. */
class KonteninApplication : Application() {
    private val database by lazy {
        androidx.room.Room.databaseBuilder(applicationContext,
            com.example.kontenin.data.local.KonteninDatabase::class.java, "kontenin.db").build()
    }
    val container: AppContainer by lazy {
        DemoAppFactory.create(
            clock = SystemClock(),
            database = database,
            context = applicationContext
        )
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onCreate() {
        super.onCreate()

        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                appScope.launch(Dispatchers.IO) {
                    try {
                        val result = container.reminderRecovery.recover(RecoveryReason.STARTUP)
                        android.util.Log.i("ReminderRecovery", "STARTUP: $result")
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        android.util.Log.w("ReminderRecovery", "Startup recovery failed", e)
                    }
                }
            }
        })
    }
}

/** MainActivity, future catalog Activity and receivers use this same graph. */
val Context.appContainer: AppContainer
    get() = (applicationContext as KonteninApplication).container
