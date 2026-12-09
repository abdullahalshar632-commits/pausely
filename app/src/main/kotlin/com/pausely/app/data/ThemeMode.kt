package com.pausely.app.data

/**
 * اختيار المستخدم للمظهر.
 *
 * النظام هو الافتراضي: التطبيق يمشي على إعداد الوضع الليلي في الجهاز، لكن
 * المستخدم يقدر يثبّت فاتح أو غامق لو عايز شكل واحد مهما كان إعداد النظام.
 */
enum class ThemeMode(val key: String) {
  System("system"),
  Light("light"),
  Dark("dark");

  companion object {
    fun fromKey(key: String?): ThemeMode = entries.firstOrNull { it.key == key } ?: System
  }
}
