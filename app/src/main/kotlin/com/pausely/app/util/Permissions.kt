package com.pausely.app.util

import android.Manifest
import android.app.Activity
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.ContextWrapper
import androidx.core.app.ActivityCompat
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Process
import android.os.PowerManager
import android.accessibilityservice.AccessibilityServiceInfo
import android.view.accessibility.AccessibilityManager
import com.pausely.app.service.BrowserWatchService
import android.provider.Settings

/**
 * الصلاحيات الخاصة التي يعتمد عليها التطبيق.
 *
 * لا شيء منها صلاحية وقتية عادية: Usage Access و Overlay تُمنح من شاشات النظام،
 * لذلك نفتح الشاشة الصحيحة ثم نعيد الفحص عند العودة — ولا نخزّن الحالة في الذاكرة.
 */
object Permissions {

  /** قراءة وقت الاستخدام تُفحص عبر AppOps لا عبر checkSelfPermission. */
  fun hasUsageAccess(context: Context): Boolean {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val mode =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        appOps.unsafeCheckOpNoThrow(
          AppOpsManager.OPSTR_GET_USAGE_STATS,
          Process.myUid(),
          context.packageName,
        )
      } else {
        @Suppress("DEPRECATION")
        appOps.checkOpNoThrow(
          AppOpsManager.OPSTR_GET_USAGE_STATS,
          Process.myUid(),
          context.packageName,
        )
      }
    return mode == AppOpsManager.MODE_ALLOWED
  }

  /** SYSTEM_ALERT_WINDOW — مطلوبة لنافذة الاحتكاك (المرحلة 3). */
  fun hasOverlay(context: Context): Boolean = Settings.canDrawOverlays(context)

  /** POST_NOTIFICATIONS مطلوبة فقط من أندرويد 13. */
  fun hasNotifications(context: Context): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
      context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
        PackageManager.PERMISSION_GRANTED
    } else {
      true
    }

  /** هل خدمة الوصول (مراقبة المتصفح) مفعّلة من إعدادات النظام؟ */
  fun hasBrowserService(context: Context): Boolean {
    // المصدر الأول: إعداد النظام نفسه. بعض الأجهزة ترجع قائمة مدير الوصول
    // ناقصة لحظات بعد التفعيل أو بعد تشغيل الخدمة، فيفضل نتحقق من الإعداد.
    val enabled =
      Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
      ).orEmpty()
    if (enabled.split(':').any { it.contains(context.packageName) }) return true

    val manager = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as AccessibilityManager
    return manager
      .getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
      .any { info ->
        val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
        serviceInfo.packageName == context.packageName &&
          serviceInfo.name == BrowserWatchService::class.java.name
      }
  }

  fun openAccessibilitySettings(context: Context) {
    context.startActivity(IntentFactory.of(Settings.ACTION_ACCESSIBILITY_SETTINGS))
  }

  /** هل التطبيق مستثنى من قيود البطارية؟ (الخدمة تعيش أطول على أجهزة OEM) */
  fun hasBatteryExemption(context: Context): Boolean {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
  }

  /**
   * طلب صلاحية وقتية من النشاط الحالي برمز ثابت.
   *
   * لا نستخدم `rememberLauncherForActivityResult`: على نسخة androidx.activity
   * الحالية تُمرَّر `requestCode` مشتقة من مفتاح نصّي، فترمي
   * `IllegalArgumentException: Can only use lower 16 bits for requestCode`
   * بمجرد الضغط على زر الصلاحية (كان ده سبب "الerror" أثناء منح الصلاحيات).
   */
  fun requestRuntimePermission(context: Context, permission: String, requestCode: Int = 1001) {
    val activity = context.findActivity()
    if (activity == null) {
      // لا نشاط (خدمة/معاينة): نفتح شاشة معلومات التطبيق حيث تُمنح الصلاحية.
      runCatching {
        context.startActivity(
          IntentFactory.of(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${context.packageName}"),
          )
        )
      }
      return
    }
    ActivityCompat.requestPermissions(activity, arrayOf(permission), requestCode)
  }

  fun openUsageAccessSettings(context: Context) {
    context.startActivity(IntentFactory.of(Settings.ACTION_USAGE_ACCESS_SETTINGS))
  }

  fun openOverlaySettings(context: Context) {
    context.startActivity(
      IntentFactory.of(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}"),
      ),
    )
  }

  fun openNotificationSettings(context: Context) {
    context.startActivity(
      IntentFactory.of(
        Settings.ACTION_APP_NOTIFICATION_SETTINGS,
        extraPackage = context.packageName,
      ),
    )
  }

  /** إذن قراءة الإشعارات لملخص الإشعارات. */
  fun hasNotificationListener(context: Context): Boolean =
    Settings.Secure.getString(
      context.contentResolver,
      "enabled_notification_listeners",
    )
      ?.split(':')
      ?.any { it.contains(context.packageName) } == true

  fun openNotificationListenerSettings(context: Context) {
    context.startActivity(IntentFactory.of(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
  }

  /** إذن «عدم الإزعاج» اللي بيستخدمه وضع الديتوكس. */
  fun hasDndAccess(context: Context): Boolean {
    val manager = context.getSystemService(NotificationManager::class.java) ?: return false
    return manager.isNotificationPolicyAccessGranted
  }

  fun openDndAccessSettings(context: Context) {
    context.startActivity(IntentFactory.of(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
  }

  /** هل وافق المستخدم على نفق VPN المحلي (DNS/منع الشبكة)؟ */
  fun hasVpnConsent(context: Context): Boolean =
    runCatching { VpnService.prepare(context) == null }.getOrDefault(false)

  /** يفتح موافقة VPN. لو الموافقة ممنوحة بالفعل، يفتح إعدادات VPN للإدارة. */
  fun openVpnAccess(context: Context) {
    val consent = runCatching { VpnService.prepare(context) }.getOrNull()
    val intent =
      if (consent != null) consent
      else IntentFactory.of(Settings.ACTION_VPN_SETTINGS)
    runCatching {
      val activity = activityOf(context)
      if (activity != null) activity.startActivity(intent)
      else context.startActivity(intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
    }
  }

  /**
   * طلب استثناء البطارية. بعض أجهزة OEM تفتقد الشاشة المباشرة،
   * فنرجع لقائمة الاستثناءات بدل الانهيار.
   */
  /** قائمة استثناءات البطارية — تُستخدم لإلغاء الاستثناء بعد منحه. */
  fun openBatteryOptimizationList(context: Context) {
    context.startActivity(IntentFactory.of(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
  }

  fun openBatteryExemptionSettings(context: Context) {
    val direct =
      IntentFactory.of(
        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
        Uri.parse("package:${context.packageName}"),
      )
    runCatching { context.startActivity(direct) }
      .onFailure {
        runCatching {
          context.startActivity(IntentFactory.of(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
      }
  }
}

/** النشاط الحالي إن وُجد — تحتاجه الشاشات لبدء نشاط نظام بنتيجة. */
fun activityOf(context: Context): Activity? = context.findActivity()

/** يبحث عن النشاط داخل سلسلة الـContext (Compose يعطي سياق النشاط عادةً). */
private fun Context.findActivity(): Activity? {
  var current: Context? = this
  while (current is ContextWrapper) {
    if (current is Activity) return current
    current = current.baseContext
  }
  return current as? Activity
}

private object IntentFactory {
  fun of(action: String, data: Uri? = null, extraPackage: String? = null) =
    android.content.Intent(action).apply {
      data?.let { this.data = it }
      if (extraPackage != null) {
        putExtra(Settings.EXTRA_APP_PACKAGE, extraPackage)
      }
    }
}
