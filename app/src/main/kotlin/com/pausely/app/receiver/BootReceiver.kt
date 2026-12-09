package com.pausely.app.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.pausely.app.data.AdvancedProtectionRepository
import com.pausely.app.data.RestoreRules
import com.pausely.app.data.SettingsRepository
import com.pausely.app.service.DnsFilterService
import com.pausely.app.service.MonitorService
import com.pausely.app.service.NetBlockService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** استئناف المراقبة بعد إعادة تشغيل الجهاز — فقط لو كان هناك تطبيقات مراقَبة. */
class BootReceiver : BroadcastReceiver() {

  override fun onReceive(context: Context, intent: Intent) {
    if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
    val pendingResult = goAsync()
    val appContext = context.applicationContext

    CoroutineScope(Dispatchers.IO).launch {
      try {
        val settings = SettingsRepository(appContext)
        val advanced = AdvancedProtectionRepository(appContext)
        val plan =
          RestoreRules.bootPlan(
            watchedApps = settings.watchedApps.first().size,
            dnsEnabled = advanced.dnsProtection.first(),
          )
        if (plan.startMonitor) runCatching { MonitorService.start(appContext) }
        if (plan.dns) DnsFilterService.sync(appContext)
        if (plan.netBlock) NetBlockService.sync(appContext, settings.netBlockedApps.first())
      } finally {
        pendingResult.finish()
      }
    }
  }
}
