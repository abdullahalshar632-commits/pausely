package com.pausely.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * قرارات الاستئناف بعد الإقلاع أو بعد قتل الخدمة: كانت جوه مستقبِلات النظام
 * بلا أي تغطية، والغلط فيها معناه إما حماية واقفة بعد كل ريستارت، أو نفقين
 * VPN بيتخانقوا على نفس الاتصال.
 */
class RestoreRulesTest {

  @Test
  fun `watched apps bring the monitor back after boot`() {
    val plan = RestoreRules.bootPlan(watchedApps = 2, dnsEnabled = false)

    assertTrue(plan.startMonitor)
  }

  @Test
  fun `nothing is started when no app is watched`() {
    val plan = RestoreRules.bootPlan(watchedApps = 0, dnsEnabled = false)

    assertFalse(plan.startMonitor)
  }

  @Test
  fun `dns wins over per-app network blocking after boot`() {
    val plan = RestoreRules.bootPlan(watchedApps = 1, dnsEnabled = true)

    assertTrue(plan.dns)
    assertFalse(plan.netBlock)
  }

  @Test
  fun `network blocking is restored when dns is off`() {
    val plan = RestoreRules.bootPlan(watchedApps = 1, dnsEnabled = false)

    assertFalse(plan.dns)
    assertTrue(plan.netBlock)
    assertEquals(false, plan.dns && plan.netBlock)
  }

  @Test
  fun `the watchdog only restarts a dead monitor with watched apps`() {
    assertTrue(RestoreRules.shouldRestartMonitor(running = false, watchedApps = 3))
    assertFalse(RestoreRules.shouldRestartMonitor(running = false, watchedApps = 0))
    assertFalse(RestoreRules.shouldRestartMonitor(running = true, watchedApps = 3))
  }
}
