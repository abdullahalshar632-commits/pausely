package com.pausely.app.service

/**
 * مراحل التنفّس اللي بتتبدّل أثناء انتظار شاشة الاحتكاك: شهيق ٤ ثواني، حبس ٢،
 * زفير ٢، وبيتكرر. الانتظار بيفضل ١٥ ثانية زي ما هو، بس بقى موجّه.
 */
enum class FrictionBreath(val seconds: Int) {
  In(4),
  Hold(2),
  Out(2),
}

/** المرحلة اللي المفروض تظهر عند الثانية [elapsedSeconds] من الانتظار. */
fun frictionBreathAt(elapsedSeconds: Int): FrictionBreath {
  val cycle = FrictionBreath.entries.sumOf { it.seconds }
  val phase = elapsedSeconds.coerceAtLeast(0) % cycle
  var edge = 0
  for (breath in FrictionBreath.entries) {
    edge += breath.seconds
    if (phase < edge) return breath
  }
  return FrictionBreath.Out
}
