package com.example.kontenin

import android.app.Application
import android.content.Context
import com.example.kontenin.demo.DemoAppFactory
import com.example.kontenin.util.SystemClock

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
}

/** MainActivity, future catalog Activity and receivers use this same graph. */
val Context.appContainer: AppContainer
    get() = (applicationContext as KonteninApplication).container
