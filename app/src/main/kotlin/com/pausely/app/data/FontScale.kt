package com.pausely.app.data

/**
 * حجم خط الواجهة.
 *
 * المقياس بيتطبّق على الهرم الطباعي كله (عناوين + جسم + تسميات) بنسبة واحدة،
 * عشان الشكل يفضل متوازن مهما اختار المستخدم.
 */
enum class FontScale(val key: String, val multiplier: Float) {
  Small("small", 0.9f),
  Medium("medium", 1.0f),
  Large("large", 1.15f),
  Huge("huge", 1.3f);

  companion object {
    fun fromKey(key: String?): FontScale = entries.firstOrNull { it.key == key } ?: Medium
  }
}
