package com.example.kontenin.demo

import com.example.kontenin.AppContainer
import com.example.kontenin.util.AppClock
import com.example.kontenin.util.SystemClock

/** Explicit demo graph; never seeds a production database. */
object DemoAppFactory {
    fun create(clock: AppClock = SystemClock(), scenario: DemoScenario = DemoScenario.SUCCESS, database: com.example.kontenin.data.local.KonteninDatabase? = null): AppContainer {
        val jobs = DemoJobGateway(clock, scenario)
        return AppContainer(jobs, DemoReminderGateway(clock, scenario),
            DemoBackupGateway(jobs, scenario, clock), DemoExternalActionGateway(scenario), clock, database)
    }
}
