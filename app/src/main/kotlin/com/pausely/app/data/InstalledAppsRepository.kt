package com.pausely.app.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager

/** تطبيق مثبَّت قابل للتشغيل، لعرضه في شاشة الاختيار. */
data class InstalledApp(
  val packageName: String,
  val label: String,
  /** من التطبيقات الأربعة المستهدفة في الـ PRD (FR-03). */
  val isTargeted: Boolean,
  /** له أيقونة في درج التطبيقات؟ نُقدّمهم أول القائمة لأنهم اللي المستخدم بيدوّر عليه. */
  val hasLauncher: Boolean = false,
)

class InstalledAppsRepository(context: Context) {

  private val context = context.applicationContext
  private val packageManager: PackageManager = this.context.packageManager

  /**
   * كل التطبيقات التي يمكن للمستخدم استخدامها: ما له أيقونة تشغيل، **زائد** أي
   * تطبيق مثبَّت للمستخدم بلا أيقونة (تطبيقات بنوافذ فقط كانت مختفية من القائمة).
   * يحتاج `QUERY_ALL_PACKAGES` على أندرويد 11+ وإلا رجع النظام قائمة ناقصة.
   */
  @Suppress("DEPRECATION")
  fun loadLaunchableApps(): List<InstalledApp> {
    val launcherIntent =
      Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val withLauncher =
      packageManager
        .queryIntentActivities(launcherIntent, 0)
        .mapNotNull { it.activityInfo?.packageName }
        .toSet()

    return packageManager
      .getInstalledApplications(0)
      .asSequence()
      .filter { info ->
        info.packageName != context.packageName &&
          (info.packageName in withLauncher ||
            info.flags and ApplicationInfo.FLAG_SYSTEM == 0)
      }
      .map { info ->
        InstalledApp(
          packageName = info.packageName,
          label = packageManager.getApplicationLabel(info).toString(),
          isTargeted = info.packageName in TARGET_PACKAGES,
          hasLauncher = info.packageName in withLauncher,
        )
      }
      // التطبيقات اللي لها أيقونة أولًا؛ خدمات النظام الداخلية تنزل آخر القائمة.
      .sortedWith(compareByDescending<InstalledApp> { it.hasLauncher }.thenBy { it.label })
      .toList()
  }

  /**
   * التطبيقات القابلة للحظر الكامل: كل ما له أيقونة تشغيل، بما فيها تطبيقات
   * النظام غير الحساسة (يوتيوب/كروم/جيميل...). نستبعد Pausely والتطبيقات التي
   * لو اتقفلت تمنع المستخدم من إدارة الجهاز أو الاتصال بالطوارئ.
   */
  fun loadBlockableApps(): List<InstalledApp> {
    val launcherIntent =
      Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val withLauncher =
      packageManager
        .queryIntentActivities(launcherIntent, 0)
        .mapNotNull { it.activityInfo?.packageName }
        .toSet()

    return packageManager
      .getInstalledApplications(0)
      .asSequence()
      .filter { info ->
        info.packageName != context.packageName &&
          info.packageName in withLauncher &&
          info.packageName !in BLOCK_EXCLUDED_PACKAGES
      }
      .map { info ->
        InstalledApp(
          packageName = info.packageName,
          label = packageManager.getApplicationLabel(info).toString(),
          isTargeted = info.packageName in TARGET_PACKAGES,
          hasLauncher = true,
        )
      }
      .sortedBy { it.label }
      .toList()
  }

  /** أسماء التطبيقات لحزم محفوظة، مع الرجوع إلى اسم الحزمة لو حُذف التطبيق. */
  fun labelsFor(packages: Collection<String>): Map<String, String> =
    packages.associateWith { packageName ->
      runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0))
          .toString()
      }
        .getOrDefault(packageName)
    }

  private companion object {
    /** تطبيقات لا تُحظر أبدًا: اللانشر، الإعدادات، الهاتف/الطوارئ والرسائل. */
    val BLOCK_EXCLUDED_PACKAGES =
      setOf(
        "com.sec.android.app.launcher",
        "com.android.launcher",
        "com.android.launcher3",
        "com.google.android.apps.nexuslauncher",
        "com.android.systemui",
        "com.android.settings",
        "com.samsung.android.settings",
        "com.android.dialer",
        "com.google.android.dialer",
        "com.samsung.android.dialer",
        "com.android.incallui",
        "com.samsung.android.incallui",
        "com.android.mms",
        "com.google.android.apps.messaging",
        "com.samsung.android.messaging",
      )

    /** أسماء الحزم الرسمية للتطبيقات المستهدفة (FR-03). */
    val TARGET_PACKAGES =
      setOf(
        "com.zhiliaoapp.musically", // TikTok
        "com.ss.android.ugc.trill", // TikTok (بعض الأسواق)
        "com.instagram.android",
        "com.facebook.katana",
        "com.snapchat.android",
      )
  }
}
