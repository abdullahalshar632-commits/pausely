package com.pausely.app.data

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/**
 * قواعد تحليل السلوك النقية (بدون Android) — قابلة للاختبار مباشرة.
 * القراءة من أحداث النظام نفسها في BehaviorInsightsRepository.
 */
object BehaviorRules {

  /** نافذة زمنية بالساعة، وتتعامل مع النوافذ اللي تعدّي منتصف الليل. */
  data class Window(val startHour: Int, val endHour: Int) {
    fun contains(hour: Int): Boolean =
      if (startHour <= endHour) hour in startHour until endHour
      else hour >= startHour || hour < endHour

    /** نهاية النافذة القادمة بعد [now]، حتى لو إحنا جواها. */
    fun endAfter(now: Long, zone: ZoneId = ZoneId.systemDefault()): Long {
      val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
      var end = today.atTime(endHour, 0).atZone(zone)
      if (end.toInstant().toEpochMilli() <= now) end = end.plusDays(1)
      return end.toInstant().toEpochMilli()
    }
  }

  enum class RiskLevel { Low, Medium, High }

  data class Risk(
    val score: Int,
    val level: RiskLevel,
    val trendPercent: Int?,
    val lateNightPercent: Int,
    val highStreakDays: Int,
  )

  /**
   * خطر الرجوع = مزيج من:
   * - ارتفاع الاستخدام آخر ٣ أيام عن خط الأساس (١٤ يوم)
   * - نسبة الاستخدام الليلي
   * - أيام متتالية فوق المعدل
   * - عدد مرات «كمّل» النهارده
   * مش تنبؤ طبي؛ مؤشر سلوكي شفاف.
   */
  fun riskScore(
    recentDailyMillis: Long,
    baselineDailyMillis: Long,
    lateNightRatio: Float,
    highStreakDays: Int,
    snoozeCount: Int,
  ): Risk {
    val trendRatio =
      if (baselineDailyMillis > 0) {
        (recentDailyMillis - baselineDailyMillis).toDouble() / baselineDailyMillis
      } else if (recentDailyMillis > 0) 0.5 else 0.0
    val trendPercent =
      if (baselineDailyMillis > 0) (trendRatio * 100).roundToInt() else null
    var score = 0
    score += (trendRatio * 45).roundToInt().coerceIn(-15, 45)
    score += (lateNightRatio.coerceIn(0f, 1f) * 35).roundToInt()
    score += (highStreakDays * 3).coerceIn(0, 12)
    score += (snoozeCount * 2).coerceIn(0, 8)
    if (baselineDailyMillis == 0L && recentDailyMillis > 0) score += 15
    score = score.coerceIn(0, 100)
    val level =
      when {
        score >= 60 -> RiskLevel.High
        score >= 35 -> RiskLevel.Medium
        else -> RiskLevel.Low
      }
    return Risk(
      score = score,
      level = level,
      trendPercent = trendPercent,
      lateNightPercent = (lateNightRatio.coerceIn(0f, 1f) * 100).roundToInt(),
      highStreakDays = highStreakDays,
    )
  }

  /**
   * قرار تنبيه الخطر: بيانات كافية + مستوى مرتفع + لم يُرسل اليوم.
   * مفصولة عن الخدمة عشان تتغطى باختبارات قابلة للتكرار.
   */
  fun shouldSendRiskAlert(
    hasData: Boolean,
    risk: Risk,
    lastAlertDate: String?,
    today: String,
  ): Boolean = hasData && risk.level == RiskLevel.High && lastAlertDate != today

  /** قرار الحماية التكيفية: الميزة مفعّلة، فيه نافذة متعلمة، والساعة داخلها. */
  fun shouldBlockAdaptive(enabled: Boolean, learnedWindow: Window?, hour: Int): Boolean =
    enabled && learnedWindow != null && learnedWindow.contains(hour)

  enum class TriggerKind { LateNight, Morning, Afternoon, Evening }

  fun triggerKind(startHour: Int): TriggerKind =
    when (startHour) {
      in 22..23, in 0..5 -> TriggerKind.LateNight
      in 6..11 -> TriggerKind.Morning
      in 12..17 -> TriggerKind.Afternoon
      else -> TriggerKind.Evening
    }

  /** أطول سلسلة أيام متتالية فوق خط الأساس، وبنقف عند أول يوم ناقص. */
  fun highStreak(daily: List<Long>, baseline: Long): Int {
    if (baseline <= 0) return 0
    var streak = 0
    for (value in daily.asReversed()) {
      if (value >= baseline * 1.2) streak++ else break
    }
    return streak
  }

  /** متوسط يومي لآخر [lastDays] أيام من قائمة يومية مرتبة من الأقدم للأحدث. */
  fun averageOfLast(daily: List<Long>, lastDays: Int): Long {
    if (daily.isEmpty() || lastDays <= 0) return 0
    return daily.takeLast(lastDays).sum() / lastDays
  }

  /** يوزّع جلسة على ساعات اليوم؛ يستخدمه تحليل النمط والمحفّز. */
  fun addToHours(hourly: LongArray, zone: ZoneId, from: Long, to: Long) {
    var cursor = from
    while (cursor < to) {
      val zoned = Instant.ofEpochMilli(cursor).atZone(zone)
      val nextHour = zoned.truncatedTo(ChronoUnit.HOURS).plusHours(1).toInstant().toEpochMilli()
      val slice = minOf(nextHour, to) - cursor
      if (slice > 0) {
        hourly[zoned.hour] += slice
        cursor += slice
      } else {
        cursor = nextHour
      }
    }
  }

  /** النافذة الليلية المتكررة: أكتر ساعة بداية، ونهايتها حسب متوسط طول الجلسة. */
  fun lateNightWindow(startHours: List<Int>, avgMinutes: Long): Window? {
    val late = startHours.filter { it >= 22 || it < 6 }
    if (late.size < 3) return null
    val start = late.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: return null
    val hours = ((avgMinutes + 59) / 60).coerceIn(1, 4).toInt()
    return Window(start, (start + hours) % 24)
  }
}
