package com.pausely.app.data

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** قواعد الحماية الذكية في صورة دوال نقية سهلة الاختبار. */
object ProtectionRules {

  /** هوية القفل الظاهر: أي تغيير في التطبيق أو السبب أو وقت النهاية يعيد بناءه. */
  data class GuardSignature(
    val packageName: String?,
    val titleRes: Int,
    val endsAt: Long,
  )

  fun needsNewGuard(current: GuardSignature?, next: GuardSignature): Boolean = current != next

  const val SMART_SNOOZE_LIMIT = 3
  const val SMART_LOCK_MILLIS = 30 * 60_000L
  const val SLEEP_START_HOUR = 22
  const val SLEEP_END_HOUR = 7

  fun shouldSmartLock(enabled: Boolean, snoozesToday: Int): Boolean =
    enabled && snoozesToday >= SMART_SNOOZE_LIMIT

  /**
   * نهاية نافذة النوم الحالية (٢٢:٠٠ → ٠٧:٠٠) أو null لو إحنا برّاها.
   * لو إحنا بعد منتصف الليل، النهاية هي ٧ الصبح في نفس اليوم؛ وقبل ١٠ بالليل مفيش نافذة.
   */
  fun sleepEnd(nowMillis: Long, zone: ZoneId = ZoneId.systemDefault()): Long? {
    val dateTime = Instant.ofEpochMilli(nowMillis).atZone(zone)
    val time = dateTime.toLocalTime()
    val start = LocalTime.of(SLEEP_START_HOUR, 0)
    val end = LocalTime.of(SLEEP_END_HOUR, 0)
    return when {
      // من ١٠ بالليل: النافذة بتخلص ٧ الصبح بكرة.
      !time.isBefore(start) ->
        dateTime.toLocalDate().plusDays(1).atTime(end).atZone(zone).toInstant().toEpochMilli()
      // من نص الليل لـ ٧ الصبح: بتخلص النهارده.
      time.isBefore(end) ->
        dateTime.toLocalDate().atTime(end).atZone(zone).toInstant().toEpochMilli()
      else -> null
    }
  }
}
