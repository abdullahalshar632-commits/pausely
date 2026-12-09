package com.pausely.app.ui.theme

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * شبكة المسافات المعتمدة: مضاعفات 4dp. أي حشو أو فاصل جديد ياخد قيمته من هنا
 * بدل رقم مكتوب في مكانه، عشان الشاشات تفضل متسقة.
 */
object PauselySpacing {
  val Xxs = 4.dp
  val Xs = 8.dp
  val Sm = 12.dp
  val Md = 16.dp
  val Lg = 20.dp
  val Xl = 24.dp
  val Xxl = 32.dp
  val Xxxl = 40.dp
  val Xxxxl = 48.dp
}

/**
 * معامل الزوايا اللي المستخدم بيختاره من «المظهر». سلّم الزوايا نفسه ثابت؛
 * اللي بيتغيّر هو المعامل، فكل الشاشات بتتناسق مع بعضها مهما كان الاختيار.
 */
object PauselyRadiusScale {
  @Volatile var factor: Float = 1f
}

/**
 * سلّم الزوايا: شريحة ١٠، زر ١٢، كارت ١٦، كارت بطل ٢٢، حوار ٢٦.
 * الزوايا أقرب للحاد عمدًا — التدوير الزائد هو اللي بيخلي الشكل عام.
 * القيم بتتضرب في معامل الاختيار وقت التركيب، فمفيش شاشة محتاجة تعديل.
 */
object PauselyRadius {
  val Chip: Dp get() = scaled(10f)
  val Button: Dp get() = scaled(12f)
  val Card: Dp get() = scaled(16f)
  val Hero: Dp get() = scaled(22f)
  val Dialog: Dp get() = scaled(26f)

  private fun scaled(base: Float): Dp = (base * PauselyRadiusScale.factor).dp
}

/** الحد الأدنى لمساحة اللمس المعتمدة. */
val MinTouchTarget = 48.dp
