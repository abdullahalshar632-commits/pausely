package com.pausely.app.data

import java.time.LocalDate
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * إعدادات التحكم في فتح التطبيقات: حد يومي لكل تطبيق، وانتظار تدريجي بعده.
 * كل الحسابات في [OpenLimitRules] عشان تختبر بدون جهاز أو DataStore.
 */
data class OpenLimitSettings(
  val enabled: Boolean = false,
  val limits: Map<String, Int> = emptyMap(),
  val initialSeconds: Int = OpenLimitRules.DEFAULT_INITIAL_SECONDS,
  val multiplier: Double = OpenLimitRules.DEFAULT_MULTIPLIER,
  val maxSeconds: Int = OpenLimitRules.DEFAULT_MAX_SECONDS,
  val progressive: Boolean = true,
)

object OpenLimitRules {

  const val DEFAULT_INITIAL_SECONDS = 10
  const val DEFAULT_MULTIPLIER = 2.0
  const val DEFAULT_MAX_SECONDS = 300
  const val DEFAULT_LIMIT = 5
  const val MIN_LIMIT = 1
  const val MAX_LIMIT = 99

  /** الاختيارات المعروضة في الشاشة — القيم نفسها محفوظة، مش فهارس. */
  val INITIAL_CHOICES = listOf(5, 10, 15, 30)
  val MULTIPLIER_CHOICES = listOf(1.5, 2.0, 3.0)
  val MAX_CHOICES = listOf(60, 180, 300, 600)

  /**
   * مدة الانتظار بالمحاولة الإضافية رقم [attempt] (تبدأ من ١).
   *
   * مثال الإعداد الافتراضي (١٠ ثوانٍ ×٢، أقصى ٥ دقائق):
   * ١٠ ← ٢٠ ← ٤٠ ← ٨٠ ← ١٦٠ ← ٣٠٠ (يتوقف عند الحد الأقصى).
   * لو الانتظار التدريجي مقفول: نفس المدة الأولى كل مرة.
   */
  fun delaySeconds(settings: OpenLimitSettings, attempt: Int): Int {
    if (attempt <= 0) return 0
    val cap = settings.maxSeconds.coerceAtLeast(1)
    val initial = settings.initialSeconds.coerceIn(1, cap)
    if (!settings.progressive) return initial
    val raw =
      initial * settings.multiplier.coerceAtLeast(1.0).pow((attempt - 1).toDouble())
    return raw.roundToInt().coerceIn(1, cap)
  }

  /** هل استهلك المستخدم حده اليومي لهذا التطبيق؟ */
  fun shouldGate(countToday: Int, limit: Int): Boolean = limit > 0 && countToday >= limit

  fun dayKey(date: LocalDate = LocalDate.now()): String = date.toString()

  /** سطر لكل تطبيق: `package=limit` — نفس أسلوب باقي التفضيلات. */
  fun encodeLimits(limits: Map<String, Int>): String =
    limits.entries
      .filter { it.key.isNotBlank() }
      .sortedBy { it.key }
      .joinToString(separator = "\n") { "${it.key}=${it.value.coerceIn(MIN_LIMIT, MAX_LIMIT)}" }

  fun decodeLimits(raw: String?): Map<String, Int> {
    if (raw.isNullOrBlank()) return emptyMap()
    return raw
      .lineSequence()
      .mapNotNull { line ->
        val separator = line.lastIndexOf('=')
        if (separator <= 0) return@mapNotNull null
        val limit = line.substring(separator + 1).toIntOrNull() ?: return@mapNotNull null
        if (limit < MIN_LIMIT) return@mapNotNull null
        line.substring(0, separator) to limit.coerceAtMost(MAX_LIMIT)
      }
      .toMap()
  }

  /** عدّاد اليوم فقط: مفاتيح `package|date` القديمة لا تُقرأ أصلًا (إعادة ضبط منتصف الليل). */
  fun dailyCounts(raw: String?, day: String = dayKey()): Map<String, Int> {
    if (raw.isNullOrBlank()) return emptyMap()
    return raw
      .lineSequence()
      .mapNotNull { line ->
        val separator = line.lastIndexOf('=')
        if (separator <= 0) return@mapNotNull null
        val key = line.substring(0, separator)
        val count = line.substring(separator + 1).toIntOrNull() ?: return@mapNotNull null
        if (key.substringAfterLast('|') != day) return@mapNotNull null
        val packageName = key.substringBeforeLast('|')
        if (packageName.isBlank()) return@mapNotNull null
        packageName to count
      }
      .toMap()
  }

  /**
   * يزيد عدّاد اليوم للتطبيق ويرجع الترميز الجديد + القيمة الجديدة.
   * الأيام القديمة تُسقط من الترميز عشان الملف ما يكبرش مع الاستخدام.
   */
  fun bumpDaily(
    raw: String?,
    packageName: String,
    day: String = dayKey(),
  ): Pair<String, Int> {
    val current = dailyCounts(raw, day).toMutableMap()
    val next = (current[packageName] ?: 0) + 1
    current[packageName] = next
    val encoded =
      current.entries
        .sortedBy { it.key }
        .joinToString(separator = "\n") { "${it.key}|$day=${it.value}" }
    return encoded to next
  }

  /** يعيد الحد اليومي للتطبيق فقط (مع إبقاء باقي التطبيقات). */
  fun clearDaily(raw: String?, packageName: String, day: String = dayKey()): String {
    val current = dailyCounts(raw, day).toMutableMap()
    current.remove(packageName)
    return current.entries
      .sortedBy { it.key }
      .joinToString(separator = "\n") { "${it.key}|$day=${it.value}" }
  }
}
