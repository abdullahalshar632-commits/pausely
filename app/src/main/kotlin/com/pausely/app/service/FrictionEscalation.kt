package com.pausely.app.service

/**
 * تصعيد الوقفة مع تكرار الزيارة لنفس التطبيق في نفس اليوم.
 *
 * أول ٣ مرات: ١٥ ثانية زي الأصل. من الرابعة: ٣٠. من السادسة: ٤٥ وبعدها **مفيش
 * تمديد** — «كمّل» مايبقاش قرار افتراضي متاح كل مرة، واللي فاضل هو القفل أو بديل
 * مفيد. الهدف إن الشاشة تفضل وقفة واعية مش زرار «تخطّي» بيتداس تلقائي.
 */
object FrictionEscalation {

  const val FIRST_VISITS = 3
  const val BASE_SECONDS = 15
  const val LONG_SECONDS = 30
  const val LONGEST_SECONDS = 45
  const val NO_CONTINUE_FROM = 6

  /** ثواني الانتظار حسب رقم الزيارة (١ = أول مرة النهارده). */
  fun waitSeconds(visitIndex: Int): Int =
    when {
      visitIndex >= NO_CONTINUE_FROM -> LONGEST_SECONDS
      visitIndex > FIRST_VISITS -> LONG_SECONDS
      else -> BASE_SECONDS
    }

  /** هل يسمح بتمديد اليوم؟ من الزيارة السادسة لأ. */
  fun allowsContinue(visitIndex: Int): Boolean = visitIndex < NO_CONTINUE_FROM

  /** هل الوقفة أطول من الأصل (عشان الشاشة تشرح السبب)؟ */
  fun isEscalated(visitIndex: Int): Boolean = visitIndex > FIRST_VISITS
}
