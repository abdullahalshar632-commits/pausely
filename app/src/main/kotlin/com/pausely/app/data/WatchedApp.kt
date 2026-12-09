package com.pausely.app.data

/** تطبيق يراقبه المستخدم مع حده اليومي. */
data class WatchedApp(val packageName: String, val limitMinutes: Int)

/**
 * ترميز بسيط للقائمة في تفضيل واحد: سطر لكل تطبيق بصيغة `package=minutes`.
 * اختير هذا الشكل لأنه يقرأه الإنسان في ملف DataStore ويسهل اختباره بلا مكتبة إضافية.
 */
internal object WatchedAppCodec {

  fun encode(apps: List<WatchedApp>): String =
    apps.joinToString(separator = "\n") { "${it.packageName}=${it.limitMinutes}" }

  fun decode(raw: String?): List<WatchedApp> {
    if (raw.isNullOrBlank()) return emptyList()
    return raw
      .lineSequence()
      .mapNotNull { line ->
        val separator = line.lastIndexOf('=')
        if (separator <= 0) return@mapNotNull null
        val packageName = line.substring(0, separator)
        val minutes = line.substring(separator + 1).toIntOrNull() ?: return@mapNotNull null
        if (minutes <= 0) null else WatchedApp(packageName, minutes)
      }
      .toList()
  }
}
