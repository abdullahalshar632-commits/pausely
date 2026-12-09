package com.pausely.app.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Telephony

/** التطبيقات الضرورية اللي بتفضل شغالة حتى مع الحظر (اتصال/رسائل). */
object EmergencyApps {

  fun packages(context: Context): Set<String> {
    val result = mutableSetOf<String>()
    val dialer =
      context.packageManager.resolveActivity(
        Intent(Intent.ACTION_DIAL),
        PackageManager.MATCH_DEFAULT_ONLY,
      )
    dialer?.activityInfo?.packageName?.let { result.add(it) }
    runCatching { Telephony.Sms.getDefaultSmsPackage(context) }.getOrNull()?.let { result.add(it) }
    return result
  }
}
