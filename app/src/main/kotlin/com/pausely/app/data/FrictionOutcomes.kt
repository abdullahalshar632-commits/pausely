package com.pausely.app.data

import java.time.LocalDate

/**
 * قرار واحد عند الوصول للحد اليومي.
 *
 * [Shown] بيتسجّل لحظة ظهور الشاشة (أو الإشعار)، والباقي بيتسجّل لما المستخدم
 * يقرر. نسبة الالتزام = «قفل» ÷ «ظهرت» — ده الرقم اللي بيقول هل التطبيق بيمنع
 * فعلًا، مش بس بيعرض.
 */
enum class FrictionOutcome(val code: String) {
  Shown("S"),
  Locked("L"),
  Continued("C"),
  Alternative("A"),
  ;

  companion object {
    fun fromCode(code: String): FrictionOutcome? = entries.firstOrNull { it.code == code }
  }
}

/** سطر واحد في السجل: اليوم + التطبيق + القرار + الأرقام وقتها. */
data class FrictionEvent(
  val date: LocalDate,
  val packageName: String,
  val outcome: FrictionOutcome,
  val usedMinutes: Int,
  val limitMinutes: Int,
  val atMillis: Long,
)

/**
 * ترميز نصي ثابت (`date|package|code|used|limit|at`) بدل قاعدة بيانات:
 * الحجم صغير (سطر لكل وصول للحد)، والقراءة كلها بتتم مرة واحدة عند العرض.
 */
object FrictionEventCodec {
  private const val FIELD_COUNT = 6
  private const val SEPARATOR = '|'

  fun encode(event: FrictionEvent): String =
    listOf(
        event.date.toString(),
        // اسم الحزمة ما بيحتويش على '|' أصلًا، والتأمين ده يمنع سطر تالف لو حصل.
        event.packageName.replace(SEPARATOR, '_'),
        event.outcome.code,
        event.usedMinutes.toString(),
        event.limitMinutes.toString(),
        event.atMillis.toString(),
      )
      .joinToString(SEPARATOR.toString())

  fun decode(line: String): FrictionEvent? {
    val parts = line.split(SEPARATOR)
    if (parts.size != FIELD_COUNT) return null
    val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return null
    val packageName = parts[1].takeIf { it.isNotBlank() } ?: return null
    val outcome = FrictionOutcome.fromCode(parts[2]) ?: return null
    return FrictionEvent(
      date = date,
      packageName = packageName,
      outcome = outcome,
      usedMinutes = parts[3].toIntOrNull() ?: 0,
      limitMinutes = parts[4].toIntOrNull() ?: 0,
      atMillis = parts[5].toLongOrNull() ?: 0L,
    )
  }

  fun encodeAll(events: Collection<FrictionEvent>): String =
    events.sortedBy { it.atMillis }.joinToString("\n") { encode(it) }

  /** السطور التالفة بتتخطّى بس — سطر واحد ما يضيّعش السجل كله. */
  fun decodeAll(raw: String?): List<FrictionEvent> =
    raw.orEmpty().lineSequence().mapNotNull { decode(it) }.toList()
}

/** نسبة الالتزام لتطبيق واحد. */
data class AppCompliance(
  val packageName: String,
  val shown: Int,
  val locked: Int,
) {
  val ratePercent: Int
    get() = if (shown <= 0) 0 else ((locked * 100) / shown).coerceIn(0, 100)
}

/**
 * ملخص فترة: الأرقام اللي بتتحوّل في الواجهة لسطر واحد مفهوم.
 * [ratePercent] = null معناها الفترة مفيهاش وصول للحد خالص.
 */
data class ComplianceStats(
  val from: LocalDate,
  val to: LocalDate,
  val shown: Int,
  val locked: Int,
  val continued: Int,
  val alternatives: Int,
  val apps: List<AppCompliance>,
  val bestDay: LocalDate?,
  val bestDayPercent: Int,
) {
  val hasData: Boolean get() = shown > 0

  // ممكن «قفل» يوصل من غير «ظهرت» في نفس النافذة (حدث قديم/ترحيل)، فالنسبة
  // بتتحصر بين ٠ و١٠٠ بدل ما تطلع ١٢٠٪ في الواجهة.
  val ratePercent: Int? get() = if (shown <= 0) null else ((locked * 100) / shown).coerceIn(0, 100)

  val topApp: AppCompliance? get() = apps.firstOrNull()

  companion object {
    const val MAX_APPS = 3

    fun of(events: List<FrictionEvent>, from: LocalDate, to: LocalDate): ComplianceStats {
      val shownByApp = HashMap<String, Int>()
      val lockedByApp = HashMap<String, Int>()
      val shownByDay = HashMap<LocalDate, Int>()
      val lockedByDay = HashMap<LocalDate, Int>()
      var shown = 0
      var locked = 0
      var continued = 0
      var alternatives = 0

      for (event in events) {
        if (event.date.isBefore(from) || event.date.isAfter(to)) continue
        when (event.outcome) {
          FrictionOutcome.Shown -> {
            shown++
            shownByApp.merge(event.packageName, 1, Int::plus)
            shownByDay.merge(event.date, 1, Int::plus)
          }
          FrictionOutcome.Locked -> {
            locked++
            lockedByApp.merge(event.packageName, 1, Int::plus)
            lockedByDay.merge(event.date, 1, Int::plus)
          }
          FrictionOutcome.Continued -> continued++
          FrictionOutcome.Alternative -> alternatives++
        }
      }

      val apps =
        shownByApp.keys
          .map { AppCompliance(it, shownByApp[it] ?: 0, lockedByApp[it] ?: 0) }
          .sortedWith(compareByDescending<AppCompliance> { it.shown }.thenBy { it.packageName })
          .take(MAX_APPS)

      // أحسن يوم = أعلى نسبة قفل بين الأيام اللي ظهرت فيها الشاشة، ولو التعادل
      // يتساوى فالأحدث أقرب لسلوك المستخدم الحالي.
      val bestDay =
        shownByDay.entries
          .filter { it.value > 0 }
          .map { entry ->
            val lockedThatDay = lockedByDay[entry.key] ?: 0
            val rate = ((lockedThatDay * 100) / entry.value).coerceIn(0, 100)
            Triple(entry.key, rate, lockedThatDay)
          }
          .sortedWith(
            compareByDescending<Triple<LocalDate, Int, Int>> { it.second }
              .thenByDescending { it.first },
          )
          .firstOrNull()

      return ComplianceStats(
        from = from,
        to = to,
        shown = shown,
        locked = locked,
        continued = continued,
        alternatives = alternatives,
        apps = apps,
        bestDay = bestDay?.first,
        bestDayPercent = bestDay?.second ?: 0,
      )
    }
  }
}
