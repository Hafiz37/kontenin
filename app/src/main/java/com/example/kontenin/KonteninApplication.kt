package com.example.kontenin

import android.app.Application
import android.content.Context
import com.example.kontenin.demo.DemoAppFactory

/** One graph per process. Room will be constructed here once in BE-02/03, not in Activities. */
class KonteninApplication : Application() {
    val container: AppContainer by lazy { DemoAppFactory.create() }
}

/** MainActivity, future catalog Activity and receivers use this same graph. */
val Context.appContainer: AppContainer
    get() = (applicationContext as KonteninApplication).container
