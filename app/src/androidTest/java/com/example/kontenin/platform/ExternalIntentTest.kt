package com.example.kontenin.platform

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.kontenin.R
import com.example.kontenin.appContainer
import com.example.kontenin.contract.OpenMapsResult
import com.example.kontenin.contract.OpenSystemSettingsResult
import com.example.kontenin.contract.PermissionStatus
import com.example.kontenin.contract.ReminderGateway
import com.example.kontenin.contract.ReminderScheduleResult
import com.example.kontenin.contract.SystemSettingsTarget
import com.example.kontenin.contract.TestReminderResult
import com.example.kontenin.demo.DemoBackupGateway
import com.example.kontenin.demo.DemoExternalActionGateway
import com.example.kontenin.demo.DemoJobGateway
import com.example.kontenin.model.Job
import com.example.kontenin.presentation.settings.SettingsViewModel
import com.example.kontenin.ui.screens.settings.SettingsScreen
import com.example.kontenin.ui.theme.KonteninTheme
import com.example.kontenin.util.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExternalIntentTest {

    @get:Rule
    val composeRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun applicationGraphUsesAndroidExternalActionGateway() {
        assertTrue(context.appContainer.externalActionGateway is AndroidExternalActionGateway)
    }

    @Test
    fun validHttpAndHttpsLinksLaunchActionViewViaUiHost() = runBlocking {
        val launchedIntents = mutableListOf<Intent>()
        val gateway = AndroidExternalActionGateway(context)
        val host = ExternalActionHost { intent -> launchedIntents.add(intent) }
        gateway.attachHost(host)

        val httpsResult = gateway.openMaps("  https://maps.google.com/?q=-7.7956,110.3695  ")
        val httpResult = gateway.openMaps("http://maps.example/venue")

        assertEquals(OpenMapsResult.Success, httpsResult)
        assertEquals(OpenMapsResult.Success, httpResult)
        assertEquals(2, launchedIntents.size)

        assertEquals(Intent.ACTION_VIEW, launchedIntents[0].action)
        assertEquals(Uri.parse("https://maps.google.com/?q=-7.7956,110.3695"), launchedIntents[0].data)
        assertTrue(launchedIntents[0].hasCategory(Intent.CATEGORY_BROWSABLE))

        assertEquals(Intent.ACTION_VIEW, launchedIntents[1].action)
        assertEquals(Uri.parse("http://maps.example/venue"), launchedIntents[1].data)

        gateway.detachHost(host)
    }

    @Test
    fun emptyOrInvalidLinksReturnErrorWithoutLaunchingIntent() = runBlocking {
        val launchedIntents = mutableListOf<Intent>()
        val gateway = AndroidExternalActionGateway(
            context = context,
            customLauncher = { launchedIntents.add(it) }
        )

        val invalidLinks = listOf(
            "",
            "   ",
            "javascript:alert(1)",
            "file:///etc/passwd",
            "content://com.example/secret",
            "tel:08123456789",
            "geo:-7.7956,110.3695",
            "https://",
            "http://   ",
            "https://maps.google.com/has space"
        )

        invalidLinks.forEach { link ->
            val result = gateway.openMaps(link)
            assertTrue("Expected Error for '$link'", result is OpenMapsResult.Error)
            assertTrue((result as OpenMapsResult.Error).message.isNotBlank())
        }

        assertTrue("No intent should be launched for invalid links", launchedIntents.isEmpty())
    }

    @Test
    fun activityNotFoundAndSecurityExceptionOnMapsReturnErrorWithoutCrash() = runBlocking {
        val notFoundGateway = AndroidExternalActionGateway(
            context = context,
            customLauncher = { throw ActivityNotFoundException("No browser") }
        )
        val notFoundResult = notFoundGateway.openMaps("https://maps.google.com/?q=Jogja")
        assertEquals(
            OpenMapsResult.Error(context.getString(R.string.err_no_maps_app)),
            notFoundResult
        )

        val securityGateway = AndroidExternalActionGateway(
            context = context,
            customLauncher = { throw SecurityException("Permission denied") }
        )
        val securityResult = securityGateway.openMaps("https://maps.google.com/?q=Jogja")
        assertEquals(
            OpenMapsResult.Error(context.getString(R.string.err_maps_access_denied)),
            securityResult
        )
    }

    @Test
    fun systemSettingsSelectsOsAppropriateIntentAndFallsBackSafely() = runBlocking {
        val launchedActions = mutableListOf<String?>()
        val api33Gateway = AndroidExternalActionGateway(
            context = context,
            sdkInt = Build.VERSION_CODES.TIRAMISU,
            customLauncher = { intent -> launchedActions.add(intent.action) }
        )

        assertEquals(
            OpenSystemSettingsResult.Success,
            api33Gateway.openSystemSettings(SystemSettingsTarget.NOTIFICATION)
        )
        assertEquals(
            OpenSystemSettingsResult.Success,
            api33Gateway.openSystemSettings(SystemSettingsTarget.EXACT_ALARM)
        )
        assertEquals(
            OpenSystemSettingsResult.Success,
            api33Gateway.openSystemSettings(SystemSettingsTarget.APP_DETAILS)
        )

        assertEquals(
            listOf(
                Settings.ACTION_APP_NOTIFICATION_SETTINGS,
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS
            ),
            launchedActions
        )

        // Pre-Android 12 (API 29) falls back to app details instead of exact alarm settings
        val api29Actions = mutableListOf<String?>()
        val api29Gateway = AndroidExternalActionGateway(
            context = context,
            sdkInt = Build.VERSION_CODES.Q,
            customLauncher = { intent -> api29Actions.add(intent.action) }
        )
        assertEquals(
            OpenSystemSettingsResult.Success,
            api29Gateway.openSystemSettings(SystemSettingsTarget.EXACT_ALARM)
        )
        assertEquals(listOf(Settings.ACTION_APPLICATION_DETAILS_SETTINGS), api29Actions)
    }

    @Test
    fun systemSettingsFailuresReturnErrorWithoutCrash() = runBlocking {
        val failingGateway = AndroidExternalActionGateway(
            context = context,
            customLauncher = { throw ActivityNotFoundException("No settings activity") }
        )
        val result = failingGateway.openSystemSettings(SystemSettingsTarget.NOTIFICATION)
        assertEquals(
            OpenSystemSettingsResult.Error(context.getString(R.string.err_open_settings_failed)),
            result
        )
    }

    @Test
    fun returningFromSettingsRefreshesPermissionStatusOnResume() {
        var currentNotificationStatus: PermissionStatus = PermissionStatus.Denied
        var currentAlarmStatus: PermissionStatus = PermissionStatus.Denied

        val fakeReminderGateway = object : ReminderGateway {
            override suspend fun getNotificationPermissionStatus(): PermissionStatus = currentNotificationStatus
            override suspend fun getExactAlarmPermissionStatus(): PermissionStatus = currentAlarmStatus
            override suspend fun testReminder(): TestReminderResult = TestReminderResult.Scheduled
            override suspend fun scheduleJobReminders(job: Job): ReminderScheduleResult =
                ReminderScheduleResult(0, 0)
            override suspend fun cancelJobReminders(jobId: Long) = Unit
        }

        val viewModel = SettingsViewModel(
            reminderGateway = fakeReminderGateway,
            externalActionGateway = DemoExternalActionGateway(),
            backupGateway = DemoBackupGateway(DemoJobGateway(clock = SystemClock()), clock = SystemClock()),
            dispatcher = Dispatchers.Main.immediate
        )

        val fakeLifecycleOwner = object : LifecycleOwner {
            val registry = LifecycleRegistry.createUnsafe(this)
            override val lifecycle: Lifecycle get() = registry
        }

        composeRule.setContent {
            KonteninTheme {
                CompositionLocalProvider(LocalLifecycleOwner provides fakeLifecycleOwner) {
                    SettingsScreen(
                        viewModel = viewModel,
                        snackbarHostState = SnackbarHostState(),
                        onSimulateNotificationTap = {}
                    )
                }
            }
        }

        composeRule.runOnUiThread {
            fakeLifecycleOwner.registry.currentState = Lifecycle.State.RESUMED
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText(context.getString(R.string.permission_banner_title))
            .assertIsDisplayed()

        // Simulate user granting permissions in OS Settings, then returning (STOPPED -> RESUMED)
        composeRule.runOnUiThread {
            fakeLifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            fakeLifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
            currentNotificationStatus = PermissionStatus.Granted
            currentAlarmStatus = PermissionStatus.Granted
            fakeLifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
            fakeLifecycleOwner.registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }

        composeRule.waitUntil(timeoutMillis = 3_000) {
            composeRule.onAllNodesWithText(context.getString(R.string.permission_banner_title))
                .fetchSemanticsNodes()
                .isEmpty()
        }
        assertEquals(PermissionStatus.Granted, viewModel.uiState.value.notificationPermissionStatus)
        assertEquals(PermissionStatus.Granted, viewModel.uiState.value.exactAlarmPermissionStatus)
    }
}
