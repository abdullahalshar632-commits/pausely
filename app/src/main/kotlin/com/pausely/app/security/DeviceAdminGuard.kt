package com.pausely.app.security

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import com.pausely.app.R
import com.pausely.app.receiver.PauselyDeviceAdminReceiver

/**
 * مسؤول الجهاز العادي (Device Admin) مش Device Owner:
 * - بيخلي إلغاء تثبيت التطبيق محتاج تعطيل المسؤول الأول من شاشة النظام.
 * - بيسمح لنا نعرف إن المستخدم بدأ تعطيل الحماية.
 *
 * ما يقدرش يمنع Force Stop أو مسح بيانات التطبيق أو إلغاء التثبيت من
 * Device Owner/ADB. ده حد أندرويد نفسه، والشرح بيظهر للمستخدم.
 */
object DeviceAdminGuard {

  fun component(context: Context): ComponentName =
    ComponentName(context, PauselyDeviceAdminReceiver::class.java)

  fun isActive(context: Context): Boolean {
    val manager = context.getSystemService(DevicePolicyManager::class.java) ?: return false
    return runCatching { manager.isAdminActive(component(context)) }.getOrDefault(false)
  }

  fun requestIntent(context: Context): Intent =
    Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
      .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, component(context))
      .putExtra(
        DevicePolicyManager.EXTRA_ADD_EXPLANATION,
        context.getString(R.string.advanced_admin_explanation),
      )

  /**
   * إزالة المسؤول لازم تتم من شاشة النظام، مش بزر مباشر جوه التطبيق:
   * كده المستخدم بيمشي على تأكيد أندرويد نفسه، ومش بنصنع طريقًا أسهل لتخطي الحماية.
   */
  fun removalIntent(): Intent = Intent(Settings.ACTION_SECURITY_SETTINGS)
}
