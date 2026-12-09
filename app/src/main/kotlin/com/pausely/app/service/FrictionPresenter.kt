package com.pausely.app.service

/** كل ما تحتاجه شاشة الاحتكاك لعرض نفسها. */
data class FrictionRequest(
  val packageName: String,
  val appLabel: String,
  val usedMinutes: Int,
  val limitMinutes: Int,
  /** جملة هدف المستخدم من أسئلة الإعداد، مثل «إنت قلت إنك عايز تذاكر أكتر.» */
  val goalLine: String? = null,
  /** فيه رقم سري؟ إذن «كمّل» لازم يفتح شاشة القفل بدل التمديد المباشر. */
  val requiresUnlock: Boolean = false,
  /** بدائل مفيدة (الخمسة الثابتة + هوايات المستخدم) بدل «كمّل». */
  val alternatives: List<String> = emptyList(),
  /** رقم ظهور شاشة الحد النهارده لهذا التطبيق (١ = أول مرة) — بيغيّر محتوى الشاشة. */
  val visitIndex: Int = 1,
)

/**
 * واجهة واحدة بتطبيقين: نافذة عائمة (الأساسي) وإشعار (الخطة البديلة FR-12).
 * الفصل هنا هو ما يجعل التحويل عند موعد 8 ديسمبر تبديلًا لسطر واحد بدل إعادة كتابة.
 */
interface FrictionPresenter {
  val isShowing: Boolean

  fun show(request: FrictionRequest)

  fun hide()
}
