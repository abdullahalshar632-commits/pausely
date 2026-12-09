package com.pausely.app.ui

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import java.util.concurrent.ConcurrentHashMap

/**
 * أيقونات التطبيقات كصور مصغّرة.
 *
 * التحويل من `Drawable` إلى `ImageBitmap` يتم مرة واحدة لكل حزمة ويُخزَّن، لأن تحويل
 * عشرات الأيقونات في كل مرة تفتح فيها الشاشة يسبب تقطيعًا واضحًا في التمرير.
 */
internal object AppIcons {

  private const val ICON_PX = 144

  private val cache = ConcurrentHashMap<String, ImageBitmap>()

  fun icon(context: Context, packageName: String): ImageBitmap? {
    cache[packageName]?.let { return it }
    val drawable =
      runCatching { context.packageManager.getApplicationIcon(packageName) }.getOrNull()
        ?: return null
    val bitmap =
      runCatching { drawable.toBitmap(ICON_PX, ICON_PX).asImageBitmap() }.getOrNull() ?: return null
    cache[packageName] = bitmap
    return bitmap
  }
}
