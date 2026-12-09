package com.pausely.app.data

/**
 * تصدير سجل الاحتكاك كـCSV للمستخدم نفسه.
 *
 * الأعمدة إنجليزية قصيرة (تاريخ، حزمة، قرار، دقايق) عشان Excel وGoogle Sheets
 * يفتحوه على طول، والمحتوى كله من جهازه — التصدير بيمشي في share sheet بس.
 */
object FrictionLogCsv {

  const val HEADER = "date,package,outcome,used_minutes,limit_minutes"

  fun build(events: List<FrictionEvent>): String = buildString {
    appendLine(HEADER)
    events.sortedBy { it.atMillis }.forEach { event ->
      appendLine(
        listOf(
            event.date.toString(),
            escape(event.packageName),
            event.outcome.name,
            event.usedMinutes.toString(),
            event.limitMinutes.toString(),
          )
          .joinToString(",")
      )
    }
  }

  /** يلف الحقل بين علامتي تنصيص لو فيه فاصلة/تنصيص/سطر جديد. */
  private fun escape(field: String): String =
    if (field.any { it == ',' || it == '"' || it == '\n' }) "\"" + field.replace("\"", "\"\"") + "\""
    else field
}
