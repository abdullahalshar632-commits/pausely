package com.pausely.app

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.pausely.app.data.AdvancedProtectionRepository
import com.pausely.app.data.ProtectionHealth
import com.pausely.app.data.TamperKind
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AdvancedProtectionPersistenceTest {

  private val context = InstrumentationRegistry.getInstrumentation().targetContext
  private lateinit var scope: CoroutineScope
  private lateinit var storeFile: File
  private lateinit var store: DataStore<Preferences>

  @Before
  fun setUp() {
    scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    storeFile = File(context.cacheDir, "advanced-test-${System.nanoTime()}.preferences_pb")
    store = PreferenceDataStoreFactory.create(scope = scope, produceFile = { storeFile })
  }

  @After
  fun tearDown() {
    scope.cancel()
    storeFile.delete()
  }

  private fun repository() = AdvancedProtectionRepository(context, store)

  @Test
  fun togglesAndEmergencyWindowPersist() = runBlocking {
    val repo = repository()
    repo.setPrivateMode(true)
    repo.setDnsProtection(true)
    repo.activateEmergency(nowMillis = 1_000L, minutes = 10)

    val reopened = repository()
    assertTrue(reopened.privateMode.first())
    assertTrue(reopened.dnsProtection.first())
    assertEquals(601_000L, reopened.emergencyUntil.first())
  }

  @Test
  fun healthAndTamperEventsPersistWithDeduplication() = runBlocking {
    val repo = repository()
    val health =
      ProtectionHealth(
        usageAccess = true,
        overlay = true,
        notifications = true,
        browserService = true,
        batteryExemption = false,
        deviceAdmin = true,
      )
    repo.saveHealth(health, nowMillis = 5_000L)
    val reopened = repository()
    assertEquals(health, reopened.currentHealth())
    assertEquals(5_000L, reopened.lastCheck.first())

    repo.recordTamper(TamperKind.Overlay, nowMillis = 10_000L)
    repo.recordTamper(TamperKind.Overlay, nowMillis = 11_000L)
    repo.recordTamper(TamperKind.DeviceAdmin, nowMillis = 12_000L)
    val events = repository().tamperEvents.first()
    assertEquals(2, events.size)
    assertTrue(events.any { it.kind == TamperKind.DeviceAdmin })
    assertTrue(events.count { it.kind == TamperKind.Overlay } == 1)
  }

  @Test
  fun dnsBlockCounterPersistsForToday() = runBlocking {
    repository().recordDnsBlock()
    repository().recordDnsBlock()
    assertEquals(2, repository().dnsBlockedToday.first())

    repository().setDnsProtection(false)
    assertFalse(repository().dnsProtection.first())
  }
}
