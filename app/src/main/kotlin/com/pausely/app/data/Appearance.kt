package com.pausely.app.data

/**
 * شكل التطبيق اللي اختاره المستخدم: قالب جاهز + تعديلات فردية فوقه.
 *
 * كل قيمة بتتخزّن كمعرّف نصي (id) مش ترتيب رقمي، عشان لو أضفنا قالب أو لون
 * جديد في المستقبل ما يتغيّرش اختيار حد محفوظ.
 */
data class AppearanceSettings(
  val preset: ThemePreset = ThemePreset.Pausely,
  val accent: AccentTone = AccentTone.Auto,
  val surface: SurfaceTone = SurfaceTone.Default,
  val corners: CornerStyle = CornerStyle.Soft,
  val motion: MotionStyle = MotionStyle.Expressive,
  val hairlines: Boolean = true,
  val glow: Boolean = true,
)

/**
 * قوالب كاملة: ألوان + سطح + زوايا + حركة افتراضية.
 *
 * [nativeDark] هو الوضع اللي القالب اتصمم عليه — بيستخدم في معرض القوالب بس
 * (عشان كل قالب يبان بشخصيته)، مش في التطبيق الفعلي: الوضع الليلي/الفاتح
 * بيفضل اختيار المستخدم.
 */
enum class ThemePreset(val id: String, val nativeDark: Boolean) {
  Pausely("pausely", nativeDark = false),
  Midnight("midnight", nativeDark = true),
  Paper("paper", nativeDark = false),
  Slate("slate", nativeDark = true),
  Rose("rose", nativeDark = false),
  Aurora("aurora", nativeDark = true),
  Terminal("terminal", nativeDark = true),
  ;

  companion object {
    fun from(id: String?): ThemePreset = entries.firstOrNull { it.id == id } ?: Pausely
  }
}

/** لون الإشارة: Auto = لون القالب نفسه. */
enum class AccentTone(val id: String) {
  Auto("auto"),
  Mint("mint"),
  Emerald("emerald"),
  Ocean("ocean"),
  Indigo("indigo"),
  Violet("violet"),
  Rose("rose"),
  Amber("amber"),
  Clay("clay"),
  Lime("lime"),
  ;

  companion object {
    fun from(id: String?): AccentTone = entries.firstOrNull { it.id == id } ?: Auto
  }
}

/** درجة سطح الخلفية — نفس القالب بمزاج مختلف. */
enum class SurfaceTone(val id: String) {
  Default("default"),
  Warm("warm"),
  Cool("cool"),
  Dim("dim"),
  ;

  companion object {
    fun from(id: String?): SurfaceTone = entries.firstOrNull { it.id == id } ?: Default
  }
}

/** شكل الزوايا — معامل بيضرب سلّم الزوايا كله. */
enum class CornerStyle(val id: String, val factor: Float) {
  Sharp("sharp", 0.22f),
  Soft("soft", 1f),
  Round("round", 1.65f),
  Pill("pill", 2.4f),
  ;

  companion object {
    fun from(id: String?): CornerStyle = entries.firstOrNull { it.id == id } ?: Soft
  }
}

/** إيقاع الحركة: تعبيري (الافتراضي)، هادي أبطأ، أو بدون حركة خالص. */
enum class MotionStyle(val id: String, val speed: Float, val enabled: Boolean) {
  Expressive("expressive", 1f, true),
  Calm("calm", 1.75f, true),
  None("none", 0f, false),
  ;

  companion object {
    fun from(id: String?): MotionStyle = entries.firstOrNull { it.id == id } ?: Expressive
  }
}
