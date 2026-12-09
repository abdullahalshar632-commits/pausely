package com.pausely.app.data

import java.time.LocalDate

/**
 * سبب فتح التطبيق — الاختيار بلمسة واحدة في شاشة الاحتكاك.
 *
 * ده أهم سؤال في التطبيق: الأرقام بتقول «كام»، والسؤال ده بيقول «ليه».
 * والمعرّفات ثابتة (`id`) لأنها بتتخزّن في سجل محلي، فأي ترجمة أو تغيير نص
 * ما بيكسرش السجل القديم.
 */
enum class UrgeReason(val id: String) {
  Boredom("bored"),
  Habit("habit"),
  Escape("escape"),
  Other("other"),
  ;

  companion object {
    fun fromId(id: String?): UrgeReason? = entries.firstOrNull { it.id == id }
  }
}

/** حصيلة أسباب الرجوع في فترة: كل سبب وعدده، والأعلى. */
data class UrgeReasonStats(val counts: Map<UrgeReason, Int> = emptyMap()) {

  val total: Int get() = counts.values.sum()

  /** أعلى سبب؛ وعند التعادل بيرجع الأقدم في الترتيب — الثبات أهم من العشوائية. */
  val top: UrgeReason?
    get() =
      counts.entries
        .sortedWith(compareByDescending<Map.Entry<UrgeReason, Int>> { it.value }.thenBy { it.key.ordinal })
        .firstOrNull()
        ?.key

  val topCount: Int get() = top?.let { counts[it] ?: 0 } ?: 0

  companion object {
    fun of(entries: List<Pair<LocalDate, UrgeReason>>, from: LocalDate, to: LocalDate): UrgeReasonStats {
      val counts = HashMap<UrgeReason, Int>()
      for ((date, reason) in entries) {
        if (date.isBefore(from) || date.isAfter(to)) continue
        counts.merge(reason, 1, Int::plus)
      }
      return UrgeReasonStats(counts)
    }
  }
}

/**
 * ترميز السجل سطر لكل اختيار (`yyyy-MM-dd|bored`) بدل قاعدة بيانات: الحجم صغير،
 * والقراءة كلها مرة واحدة عند العرض. السطر التالف بيتخطّى لوحده.
 */
object UrgeReasonLog {
  private const val SEPARATOR = '|'
  private const val FIELD_COUNT = 2

  fun encode(date: LocalDate, reason: UrgeReason): String = "$date$SEPARATOR${reason.id}"

  fun decode(line: String): Pair<LocalDate, UrgeReason>? {
    val parts = line.split(SEPARATOR)
    if (parts.size != FIELD_COUNT) return null
    val date = runCatching { LocalDate.parse(parts[0]) }.getOrNull() ?: return null
    val reason = UrgeReason.fromId(parts[1]) ?: return null
    return date to reason
  }

  fun encodeAll(entries: List<Pair<LocalDate, UrgeReason>>): String =
    entries.joinToString("\n") { (date, reason) -> encode(date, reason) }

  fun decodeAll(raw: String?): List<Pair<LocalDate, UrgeReason>> =
    raw.orEmpty().lineSequence().mapNotNull { decode(it) }.toList()
}
