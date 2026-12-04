package com.example.kontenin.reminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.kontenin.contract.AlarmPrecision
import com.example.kontenin.contract.AlarmResult
import com.example.kontenin.contract.ReminderAlarm
import com.example.kontenin.contract.ReminderAlarmPort
import com.example.kontenin.contract.ReminderCapabilities
import com.example.kontenin.contract.ReminderKey
import com.example.kontenin.contract.ReminderKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.hamcrest.MatcherAssert.assertThat
import org.hamcrest.Matchers.*
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
class AlarmAdapterTest {

    private lateinit var context: Context
    private lateinit var adapter: AlarmManagerAdapter
    private lateinit var alarmManager: AlarmManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        adapter = AlarmManagerAdapter(
            context = context,
            receiverAction = "com.example.kontenin.test.REMINDER",
            dispatcher = Dispatchers.Unconfined,
            exactAlarmPermissionChecker = { true }
        )
    }

    @After
    fun cleanUp() = runBlocking {
        adapter.registeredKeys().forEach { adapter.cancel(it) }
    }

    @Test
    fun scheduleAndCancelUsesStableIdentity() = runBlocking {
        val key = ReminderKey(123L, ReminderKind.H7)
        val triggerAtMillis = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(1)
        val alarm = ReminderAlarm(key, triggerAtMillis)

        val scheduleResult = adapter.schedule(alarm, AlarmPrecision.EXACT)
        assertThat(scheduleResult, instanceOf(AlarmResult.Scheduled::class.java))

        val registeredKeys = adapter.registeredKeys()
        assertTrue(registeredKeys.contains(key))

        val cancelResult = adapter.cancel(key)
        assertThat(cancelResult, instanceOf(AlarmResult.Cancelled::class.java))

        val registeredKeysAfter = adapter.registeredKeys()
        assertFalse(registeredKeysAfter.contains(key))
    }

    @Test
    fun multipleReminderKindsForSameJobHaveDistinctIdentities() = runBlocking {
        val jobId = 456L
        val kinds = ReminderKind.values()
        val triggerAtMillis = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(2)

        for (kind in kinds) {
            val key = ReminderKey(jobId, kind)
            val alarm = ReminderAlarm(key, triggerAtMillis)
            val result = adapter.schedule(alarm, AlarmPrecision.EXACT)
            assertThat(result, instanceOf(AlarmResult.Scheduled::class.java))
        }

        val registeredKeys = adapter.registeredKeys()
        assertEquals(4, registeredKeys.size)

        for (kind in kinds) {
            val key = ReminderKey(jobId, kind)
            val result = adapter.cancel(key)
            assertThat(result, instanceOf(AlarmResult.Cancelled::class.java))
        }
    }

    @Test
    fun scheduleWithInexactPrecisionWorks() = runBlocking {
        val key = ReminderKey(789L, ReminderKind.THREE_HOURS)
        val triggerAtMillis = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(3)
        val alarm = ReminderAlarm(key, triggerAtMillis)

        val result = adapter.schedule(alarm, AlarmPrecision.INEXACT)
        assertThat(result, instanceOf(AlarmResult.Scheduled::class.java))
        val scheduled = result as AlarmResult.Scheduled
        assertEquals(AlarmPrecision.INEXACT, scheduled.precision)
    }

    @Test
    fun capabilitiesReturnsCorrectPermissions() = runBlocking {
        val capabilities = adapter.capabilities()
        assertNotNull(capabilities)
        val expectedNotifications = android.os.Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
        assertEquals(expectedNotifications, capabilities.notificationsAllowed)
        assertTrue(capabilities.exactAlarmsAllowed)
    }

    @Test
    fun cancelNonExistentKeyReturnsCancelled() = runBlocking {
        val key = ReminderKey(999L, ReminderKind.H1)
        val result = adapter.cancel(key)
        assertThat(result, instanceOf(AlarmResult.Cancelled::class.java))
    }

    @Test
    fun scheduleSameKeyTwiceUpdatesAlarm() = runBlocking {
        val key = ReminderKey(111L, ReminderKind.H3)
        val trigger1 = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(1)
        val trigger2 = System.currentTimeMillis() + TimeUnit.HOURS.toMillis(2)
        
        val alarm1 = ReminderAlarm(key, trigger1)
        val alarm2 = ReminderAlarm(key, trigger2)

        val result1 = adapter.schedule(alarm1, AlarmPrecision.EXACT)
        assertThat(result1, instanceOf(AlarmResult.Scheduled::class.java))

        val result2 = adapter.schedule(alarm2, AlarmPrecision.EXACT)
        assertThat(result2, instanceOf(AlarmResult.Scheduled::class.java))

        val registeredKeys = adapter.registeredKeys()
        assertTrue(registeredKeys.contains(key))
    }
}