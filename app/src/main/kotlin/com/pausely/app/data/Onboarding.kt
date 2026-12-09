package com.pausely.app.data

import androidx.annotation.StringRes
import com.pausely.app.R

/**
 * سبب التقليل (سؤال اختياري): يظهر كجملة داخل شاشة الاحتكاك.
 * الهدف: تذكير المستخدم بكلامه هو، لا بسؤال عام.
 */
enum class ReductionGoal(
  val key: String,
  @StringRes val labelRes: Int,
  @StringRes val frictionLineRes: Int,
) {
  Study("study", R.string.goal_study, R.string.goal_line_study),
  Sleep("sleep", R.string.goal_sleep, R.string.goal_line_sleep),
  Focus("focus", R.string.goal_focus, R.string.goal_line_focus),
  Awareness("awareness", R.string.goal_aware, R.string.goal_line_aware);

  companion object {
    fun fromKey(key: String?): ReductionGoal? = values().firstOrNull { it.key == key }
  }
}

/** أكتر وقت يمرّر فيه المستخدم (سؤال اختياري) — بذرة الإحصائيات القادمة. */
enum class ScrollWindow(val key: String, @StringRes val labelRes: Int) {
  BeforeSleep("before_sleep", R.string.scroll_before_sleep),
  Study("study", R.string.scroll_study),
  Commute("commute", R.string.scroll_commute),
  AllDay("all_day", R.string.scroll_all_day);

  companion object {
    fun fromKey(key: String?): ScrollWindow? = values().firstOrNull { it.key == key }
  }
}
