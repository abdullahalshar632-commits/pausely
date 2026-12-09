package com.pausely.app.util

import android.Manifest
import android.app.Notification
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * ينشر إشعارًا بعد التأكد من صلاحية POST_NOTIFICATIONS.
 *
 * الفحص inline في نفس الدالة (مش في مساعد بيتنادى من بعيد) عشان لينت يقدر
 * يتأكد إن النداء محمي؛ و`runCatching` بيمسك أي SecurityException من أجهزة OEM.
 *
 * بيرجّع true لو الإشعار اتنشر فعلًا، وبينادي [onError] لو النشر رمى استثناء.
 */
fun notifyIfPermitted(
  context: Context,
  id: Int,
  notification: Notification,
  onError: ((Throwable) -> Unit)? = null,
): Boolean {
  if (
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
      ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
        PackageManager.PERMISSION_GRANTED
  ) {
    return false
  }
  return runCatching {
      NotificationManagerCompat.from(context).notify(id, notification)
    }
    .onFailure { onError?.invoke(it) }
    .isSuccess
}
