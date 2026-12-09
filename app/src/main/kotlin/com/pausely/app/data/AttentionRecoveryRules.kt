package com.pausely.app.data

import kotlin.math.roundToInt

/** التمارين الخمسة — المعرّف هو اللي بيتحفظ محليًا. */
enum class AttentionExercise(val id: String) {
  SpanTest("span_test"),
  Reading("reading"),
  Distraction("distraction"),
  DeepFocus("deep_focus"),
  MindfulScroll("mindful_scroll");

  companion object {
    fun fromId(id: String): AttentionExercise? = entries.firstOrNull { it.id == id }
  }
}

/**
 * حسابات استعادة الانتباه — مؤشرات سلوكية للتدريب فقط.
 * مفيش هنا أي قياس طبي أو تشخيص؛ كلها نسب من أداء التمرين نفسه.
 */
object AttentionRecoveryRules {

  /** مراحل التركيز العميق بالدقائق؛ بنزوّد المدة بعد كل جلسة مكتملة. */
  val FOCUS_STAGES = listOf(5, 10, 15, 20, 25)

  /** أقل دقة في القراءة تسمح بالانتقال للمستوى اللي بعده. */
  const val READING_PASS_SCORE = 50

  fun percent(part: Int, total: Int): Int =
    if (total <= 0) 0
    else ((part.toFloat() / total) * 100).roundToInt().coerceIn(0, 100)

  /** دقة رصد الهدف مع خصم لكل ضغطة في غير وقته. */
  fun spanScore(hits: Int, targets: Int, falseTaps: Int): Int {
    if (targets <= 0) return 0
    val raw = percent(hits, targets) - falseTaps * 10
    return raw.coerceIn(0, 100)
  }

  /** قرارات صح في تمرين المقاومة (ضغط الهدف + الامتناع عن المشتت). */
  fun distractionScore(correctDecisions: Int, totalTrials: Int): Int =
    percent(correctDecisions, totalTrials)

  /** دقة إجابة أسئلة القراءة؛ مستوى القراءة نفسه هو مقياس التحمل. */
  fun readingScore(correct: Int, total: Int): Int = percent(correct, total)

  /**
   * المستوى التالي في القراءة: ١ → ٢ بعد اجتياز ١، و٢ → ٣ بعد اجتياز ٢.
   * لو المستوى اتجاوز قبل كده، منقفش عنده تاني.
   */
  fun readingLevel(completedLevels: Set<Int>): Int {
    var level = 1
    while (level < 3 && completedLevels.contains(level)) level++
    return level
  }

  /** مدة الجلسة القادمة من التركيز العميق حسب عدد الجلسات المكتملة. */
  fun focusMinutes(completedFocusSessions: Int): Int =
    FOCUS_STAGES[completedFocusSessions.coerceIn(0, FOCUS_STAGES.lastIndex)]

  /** رقم المرحلة الحالية (١–٥) لعرضها للمستخدم. */
  fun focusStage(completedFocusSessions: Int): Int =
    completedFocusSessions.coerceIn(0, FOCUS_STAGES.lastIndex) + 1

  /** نسبة الوقفات الواعية اللي خلّصها المستخدم. */
  fun mindfulScore(pauses: Int, totalCards: Int): Int = percent(pauses, totalCards)
}
