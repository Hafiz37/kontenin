package com.example.kontenin.demo

import com.example.kontenin.AppContainer
import com.example.kontenin.BuildConfig
import com.example.kontenin.contract.CatalogGateway
import com.example.kontenin.data.remote.HttpCatalogGateway
import com.example.kontenin.data.RoomBackupGateway
import com.example.kontenin.data.RoomJobGateway
import com.example.kontenin.util.AppClock
import com.example.kontenin.util.SystemClock

/** Transitional graph: Room/HTTP are real; device adapters remain demo until their tasks. */
object DemoAppFactory {
    fun create(
        clock: AppClock = SystemClock(),
        scenario: DemoScenario = DemoScenario.SUCCESS,
        database: com.example.kontenin.data.local.KonteninDatabase? = null,
        catalogGateway: CatalogGateway = HttpCatalogGateway.create(BuildConfig.CATALOG_BASE_URL)
    ): AppContainer {
        return when (scenario) {
            DemoScenario.SUCCESS, DemoScenario.EMPTY_DATA, DemoScenario.LARGE_DATASET -> {
                val db = database ?: throw IllegalStateException("Database required for production gateway")
                val jobs = RoomJobGateway(db.jobDao(), clock)
                val backupGateway = RoomBackupGateway(db.jobDao())
                AppContainer(jobs, DemoReminderGateway(clock, scenario),
                    backupGateway, DemoExternalActionGateway(scenario), clock, database, catalogGateway)
            }
            else -> {
                val jobs = DemoJobGateway(clock, scenario)
                val backupGateway = DemoBackupGateway(jobs, scenario, clock)
                AppContainer(jobs, DemoReminderGateway(clock, scenario),
                    backupGateway, DemoExternalActionGateway(scenario), clock, database, catalogGateway)
            }
        }
    }
}
