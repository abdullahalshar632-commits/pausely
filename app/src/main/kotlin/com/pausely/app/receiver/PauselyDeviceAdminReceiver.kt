package com.pausely.app.receiver

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import com.pausely.app.R
import com.pausely.app.data.AdvancedProtectionRepository
import com.pausely.app.data.TamperKind
import com.pausely.app.security.TamperNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * مستقبل مسؤول الجهاز: وجوده نشطًا يخلي إلغاء التثبيت محتاج تعطيل المسؤول.
 * بنسجّل محاولة التعطيل قبل التأكيد، ووقت التعطيل نفسه، كأحداث تلاعب.
 */
class PauselyDeviceAdminReceiver : DeviceAdminReceiver() {

  override fun onDisableRequested(context: Context, intent: Intent): CharSequence {
    record(context, TamperKind.DeviceAdmin)
    return context.getString(R.string.advanced_admin_disable_warning)
  }

  override fun onDisabled(context: Context, intent: Intent) {
    record(context, TamperKind.DeviceAdmin)
  }

  private fun record(context: Context, kind: TamperKind) {
    val appContext = context.applicationContext
    val pending = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
      try {
        AdvancedProtectionRepository(appContext).recordTamper(kind)
        TamperNotifier.notify(appContext, listOf(kind))
      } finally {
        pending.finish()
      }
    }
  }
}
