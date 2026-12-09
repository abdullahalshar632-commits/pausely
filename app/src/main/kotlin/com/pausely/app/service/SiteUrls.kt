package com.pausely.app.service

/**
 * قراءة النطاق من نص الشاشة — منطق نقي بلا أي اعتماد على أندرويد، فبيتختبر
 * كوحدة واحدة. الخدمة بتجمع النصوص، والقراءة نفسها بتتم هنا.
 *
 * ليه ده ملف لوحده؟ لأن ده أخطر جزء في الحجب: لو الرابط اتقرا غلط، إما موقع
 * مخل يعدّي، أو موقع بريء يتمنع. وكان مستخبي جوه الـ service من غير أي تست.
 */
object SiteUrls {

  private val URL_REGEX =
    Regex(
      "^(?:https?://)?(?:www\\.)?([a-z0-9-]+(?:\\.[a-z0-9-]+)+)(?::\\d+)?(?:[/?#].*)?$",
      RegexOption.IGNORE_CASE,
    )

  private val HOST_TOKEN = Regex("((?:[a-z0-9-]+\\.)+[a-z]{2,})", RegexOption.IGNORE_CASE)

  /** أقصى طول نص بنعتبره رابطًا — العناوين الطويلة جمل، مش نطاقات. */
  private const val MAX_URL_LENGTH = 200

  /**
   * يستخرج النطاق من نص يشبه رابطًا، وإلا null.
   * مهم: واجهة عربية/مختلطة تجعل Chrome يحيط الرابط بعلامات اتجاه غير مرئية
   * (U+200E/U+200F/U+202A..)، وهذه تمنع مطابقة الرابط — فنتخلص منها أولًا.
   */
  fun domainOf(text: String): String? {
    val trimmed = text.filterNot { it.isBidiOrInvisible() }.trim()
    if (trimmed.isEmpty() || trimmed.length > MAX_URL_LENGTH) return null
    if (trimmed.any { it.isWhitespace() }) return null
    val match = URL_REGEX.matchEntire(trimmed) ?: return null
    val host = match.groupValues[1].lowercase().removePrefix("www.")
    val tld = host.substringAfterLast('.')
    if (tld.length < 2 || tld.any { !it.isLetter() }) return null
    return host
  }

  /**
   * يستخرج نطاقًا من نص حر (عنوان نافذة أو عنوان صفحة)، مثل
   * "Chrome: xvideos-test.example" ⇦ "xvideos-test.example".
   */
  fun domainInText(text: String): String? {
    val cleaned = text.filterNot { it.isBidiOrInvisible() }
    return HOST_TOKEN.findAll(cleaned)
      .map { it.groupValues[1].lowercase().removePrefix("www.") }
      .firstOrNull { host -> host.substringAfterLast('.').length >= 2 }
  }

  private fun Char.isBidiOrInvisible(): Boolean {
    val code = code
    return code in 0x200B..0x200F || code in 0x202A..0x202E ||
      code in 0x2066..0x2069 || code == 0xFEFF || code == 0x00AD
  }
}
