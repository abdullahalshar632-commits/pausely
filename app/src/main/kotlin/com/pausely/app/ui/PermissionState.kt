package com.pausely.app.ui

import android.content.Context
import androidx.compose.runtime.Immutable
import com.pausely.app.security.DeviceAdminGuard
import com.pausely.app.util.Permissions

/** حالة الصلاحيات كما هي الآن على الجهاز — تُقرأ من النظام، لا تُخزَّن. */
@Immutable
data class PermissionState(
  val usageAccess: Boolean,
  val overlay: Boolean,
  val notifications: Boolean,
  val batteryExempt: Boolean,
  val browserService: Boolean,
  val deviceAdmin: Boolean = false,
  val notificationListener: Boolean = false,
  val dndAccess: Boolean = false,
  val vpnConsent: Boolean = false,
) {
  /** الاستخدام والعرض إلزاميان؛ الإشعارات مطلوبة لكن لا تمنع البدء (FR-01). */
  val canStart: Boolean
    get() = usageAccess && overlay

  val grantedCount: Int
    get() = listOf(usageAccess, overlay, notifications, browserService, batteryExempt).count { it }

  val allGranted: Boolean
    get() = grantedCount == 5

  /** الصلاحيات الأساسية فقط: الاستخدام والعرض. */
  val requiredMissingCount: Int
    get() = listOf(usageAccess, overlay).count { !it }

  /** صلاحيات الحماية المتقدمة: مسؤول الجهاز، VPN، ملخص الإشعارات، وعدم الإزعاج. */
  val advancedGrantedCount: Int
    get() = listOf(deviceAdmin, vpnConsent, notificationListener, dndAccess).count { it }

  companion object {
    fun read(context: Context): PermissionState =
      PermissionState(
        usageAccess = Permissions.hasUsageAccess(context),
        overlay = Permissions.hasOverlay(context),
        notifications = Permissions.hasNotifications(context),
        deviceAdmin = DeviceAdminGuard.isActive(context),
        notificationListener = Permissions.hasNotificationListener(context),
        dndAccess = Permissions.hasDndAccess(context),
        vpnConsent = Permissions.hasVpnConsent(context),
        batteryExempt = Permissions.hasBatteryExemption(context),
        browserService = Permissions.hasBrowserService(context),
      )
  }
}
