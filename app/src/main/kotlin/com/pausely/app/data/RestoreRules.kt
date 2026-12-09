package com.pausely.app.data

/**
 * قرارات استئناف الحماية بعد إقلاع الجهاز أو بعد ما النظام يقتل الخدمة.
 *
 * الحاجات دي كانت مكتوبة جوه مستقبِلات النظام، والباقي منها (إعادة التشغيل بعد
 * البوت، والأولوية بين DNS ومنع الشبكة) مالوش تغطية لأن تجربته محتاجة جهاز
 * حقيقي وإعادة تشغيل. القرار هنا نقي ومتستَّر، والمستقبِل بينفّذ الحكم بس.
 */
object RestoreRules {

  /** اللي لازم يتعمل بعد الإقلاع. */
  data class BootPlan(
    val startMonitor: Boolean,
    val dns: Boolean,
    val netBlock: Boolean,
  )

  /**
   * المراقبة ترجع لو فيه تطبيقات مختارة. DNS ومنع الشبكة بيستخدموا نفس نفق
   * الـVPN، فالاتنين ما بيشتغلوش مع بعض: DNS له الأولوية لو مفعّل.
   */
  fun bootPlan(watchedApps: Int, dnsEnabled: Boolean): BootPlan =
    BootPlan(
      startMonitor = watchedApps > 0,
      dns = dnsEnabled,
      netBlock = !dnsEnabled,
    )

  /** الفحص الدوري بيرجّع الخدمة لو واقفة وفيه تطبيقات فعلًا محتاجة مراقبة. */
  fun shouldRestartMonitor(running: Boolean, watchedApps: Int): Boolean =
    !running && watchedApps > 0
}
