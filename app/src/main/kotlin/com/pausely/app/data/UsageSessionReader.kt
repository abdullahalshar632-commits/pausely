package com.pausely.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** جلسة استخدام مقصوصة على النطاق المطلوب. */
internal data class AppUsageSession(
  val packageName: String,
  val start: Long,
  val end: Long,
  /** لحظة الدخول الأصلية، حتى لو الجلسة بدأت قبل النطاق وتم قصّها. */
  val openedAt: Long = start,
  /**
   * الجلسة اتقفلت بحدث حقيقي (توقف النشاط أو قفل الشاشة). الجلسات اللي بتتقفل
   * عند نهاية النطاق بس (finish) مش موثوقة: لو حدث توقف اتضاع — زي ما بيحصل لو
   * الجهاز نام أو المحاكي اتوقف مؤقتًا — بتطلع بطول الفترة كلها.
   */
  val closedByEvent: Boolean = true,
) {
  val millis: Long
    get() = end - start
}

/** فتحة تطبيق = أول ظهور للحزمة بعد ما كانت مخفية بالكامل. */
internal data class AppOpening(val packageName: String, val at: Long)

/** تطبيقات مش فتحات للمستخدم: اللانشر، واجهة النظام، الإعدادات، وأندرويد نفسه. */
internal val SYSTEM_UI_PACKAGES =
  setOf(
    "com.sec.android.app.launcher",
    "com.android.launcher",
    "com.android.launcher3",
    "com.google.android.apps.nexuslauncher",
    "com.android.systemui",
    "com.android.settings",
    "com.samsung.android.settings",
    "com.android.permissioncontroller",
    "com.google.android.permissioncontroller",
    // مثبّت الحزم وشاشة إعداد الجهاز مش استخدام بيهمّ المستخدم.
    "com.android.packageinstaller",
    "com.google.android.packageinstaller",
    "com.google.android.setupwizard",
    "com.android.providers.settings",
  )

/** واجهات النظام اللي بتظهر فوق التطبيق من غير ما المستخدم يسيبه (لوحة الإشعارات). */
internal val SHADE_PACKAGES = setOf("com.android.systemui")

/**
 * القاعدة الوحيدة لعدّ الفتحات: نمشي على سجل الظهور بالترتيب ونسقط واجهات النظام.
 * لوحة الإشعارات مش فتحة ومش بتقطع اللي قبلها، لكن اللانشر/الإعدادات فاصل حقيقي،
 * والتطبيق المتكرر ورا بعضه بيتحسب مرة واحدة. أي عدّاد للفتحات لازم يمرّ من هنا.
 */
private inline fun forEachCountedOpening(
  opens: List<AppOpening>,
  ignoredPackages: Set<String>,
  crossinline onCounted: (AppOpening) -> Unit,
) {
  var last: String? = null
  opens.sortedBy { it.at }.forEach { opening ->
    val pkg = opening.packageName
    if (pkg in ignoredPackages) {
      // لوحة الإشعارات مش فتحة ومش بتقطع اللي قبلها، لكن اللانشر/الإعدادات فاصل حقيقي.
      if (pkg !in SHADE_PACKAGES) last = null
      return@forEach
    }
    if (pkg == last) return@forEach
    last = pkg
    onCounted(opening)
  }
}

/** فتحات كل تطبيق في الفترة المطلوبة. */
internal fun countOpensByPackage(
  opens: List<AppOpening>,
  ignoredPackages: Set<String> = SYSTEM_UI_PACKAGES,
): Map<String, Int> {
  val counts = HashMap<String, Int>()
  forEachCountedOpening(opens, ignoredPackages) { opening ->
    counts[opening.packageName] = (counts[opening.packageName] ?: 0) + 1
  }
  return counts
}

/** نفس القاعدة، لكن مجموع الفتحات لكل يوم (مؤشر «فتحات التطبيقات» في التقدم). */
internal fun countAppOpenings(
  opens: List<AppOpening>,
  startDate: LocalDate,
  endDate: LocalDate,
  zone: ZoneId,
  ignoredPackages: Set<String> = SYSTEM_UI_PACKAGES,
): Map<LocalDate, Int> {
  val counts = HashMap<LocalDate, Int>()
  forEachCountedOpening(opens, ignoredPackages) { opening ->
    val day = Instant.ofEpochMilli(opening.at).atZone(zone).toLocalDate()
    if (!day.isBefore(startDate) && !day.isAfter(endDate)) {
      counts[day] = (counts[day] ?: 0) + 1
    }
  }
  return counts
}

/**
 * يبني جلسات الاستخدام من أحداث النظام.
 *
 * التطبيق ممكن يكون له أكتر من نشاط ظاهر في نفس اللحظة (صورة داخل صورة، انقسام
 * شاشة، أو نشاط في الخلفية لسه ظاهر)، وده اللي بيخلي وقت فيسبوك مثلاً أطول من
 * الوقت اللي التطبيق بيحسبه لو افتكر إن تطبيق واحد بس هو اللي في المقدمة.
 * فبنعدّ الأنشطة المفتوحة لكل حزمة، والحزمة بتتعامل كـ«مستخدمة» طول ما فيه
 * نشاط واحد منها على الأقل RESUMED، وبتتقفل لما آخر نشاط ليها يقفل أو الشاشة
 * تتقفل.
 *
 * كل الجلسات بتتقصّ على [rangeStart] و[rangeEnd]، فجلسة عدّت نص الليل تتحسب
 * منها الفترة اللي في النطاق بس.
 */
internal class UsageSessionReader(
  private val rangeStart: Long,
  private val rangeEnd: Long,
) {
  private val result = mutableListOf<AppUsageSession>()

  /** الحزمة ← الأنشطة المفتوحة فيها (معرّف النشاط، أو [FALLBACK_INSTANCE]). */
  private val openInstances = HashMap<String, MutableSet<Int>>()

  /** بداية الفترة المتصلة اللي الحزمة ظاهرة فيها. */
  private val openSince = HashMap<String, Long>()

  /** سجل ظهور كل حزمة بعد ما كانت مخفية (حتى اللي قبل النطاق). */
  private val openingList = mutableListOf<AppOpening>()

  val sessions: List<AppUsageSession>
    get() = result

  /** فتحات التطبيقات: كل ظهور بعد اختفاء، مش كل نشاط داخلي. */
  val opens: List<AppOpening>
    get() = openingList

  /** هل شفنا حدثًا داخل النطاق؟ لو لا، ممكن نرجع لإحصاء النظام القديم. */
  var sawEventInRange = false
    private set

  /** آخر حدث شفناه، عشان نكشف الفجوات اللي فيها الجهاز كان مقفول. */
  private var lastEventAt: Long? = null

  /** نشاط ظهر في المقدمة. [instanceId] بيفرّق أنشطة نفس التطبيق عن بعضها. */
  fun onResumed(packageName: String?, instanceId: Int?, at: Long) {
    mark(at)
    val pkg = packageName?.takeIf { it.isNotBlank() } ?: return
    val instances = openInstances.getOrPut(pkg) { HashSet() }
    if (instances.isEmpty()) {
      openSince[pkg] = at
      openingList += AppOpening(pkg, at)
    }
    instances.add(instanceId ?: FALLBACK_INSTANCE)
  }

  /** نشاط واحد اتقفل (توقف أو اتحوّل لغيره). الحزمة تقفل بس لما تفضى. */
  fun onClosed(packageName: String?, instanceId: Int?, at: Long) {
    mark(at)
    val pkg = packageName?.takeIf { it.isNotBlank() } ?: return
    val instances = openInstances[pkg] ?: return
    instances.remove(instanceId ?: FALLBACK_INSTANCE)
    if (instances.isEmpty()) close(pkg, at, byEvent = true)
  }

  fun onScreenOff(at: Long) {
    mark(at)
    openInstances.keys.toList().forEach { close(it, at, byEvent = true) }
  }

  /**
   * نهاية القراءة: الجلسات اللي مازالت مفتوحة بتتقفل على وقتها المتوقّع، مش
   * على نهاية النطاق. من غير كده، تطبيق كان مفتوح قبل ما الجهاز ينام بياخد
   * طول الفترة كلها (شوفناها ٢٦ ساعة في يوم واحد).
   */
  fun finish() {
    openInstances.keys.toList().forEach { pkg ->
      val since = openSince[pkg] ?: rangeEnd
      close(pkg, minOf(rangeEnd, since + MAX_UNCLOSED_SESSION_MILLIS), byEvent = false)
    }
  }

  private fun mark(at: Long) {
    if (at in rangeStart until rangeEnd) sawEventInRange = true
    val last = lastEventAt
    if (last != null && at - last > MAX_EVENT_GAP_MILLIS) {
      // فجوة طويلة من غير أي حدث = الجهاز كان مقفول أو نايم. أي تطبيق لسه
      // «مفتوح» في السجل اتقفل وقت آخر حدث معروف، مش عند بداية الفجوة الجديدة.
      openInstances.keys.toList().forEach { close(it, last, byEvent = true) }
    }
    if (last == null || at > last) lastEventAt = at
  }

  private fun close(packageName: String, at: Long, byEvent: Boolean) {
    val since = openSince.remove(packageName) ?: return
    openInstances.remove(packageName)
    val from = maxOf(since, rangeStart)
    val to = minOf(at, rangeEnd)
    if (to > from) {
      result +=
        AppUsageSession(
          packageName = packageName,
          start = from,
          end = to,
          openedAt = since,
          closedByEvent = byEvent,
        )
    }
  }

  private companion object {
    /** نسخة احتياطية على إصدارات أندرويد اللي مش بتعطي معرّف نشاط. */
    const val FALLBACK_INSTANCE = 0

    /** أقصى مدة نثق فيها لجلسة مالهاش حدث إغلاق (ساعتين). */
    const val MAX_UNCLOSED_SESSION_MILLIS = 2 * 60 * 60 * 1000L

    /** فجوة ٣ ساعات من غير أي حدث استخدام = الجهاز كان مقفول أو نايم. */
    const val MAX_EVENT_GAP_MILLIS = 3 * 60 * 60 * 1000L
  }
}
