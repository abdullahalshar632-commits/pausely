package com.pausely.app

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * كل لغة لازم يكون عندها نفس مفاتيح النص الافتراضي (١١ لغة)، ونفس وسائط
 * التنسيق (%1$s ...) داخل كل مفتاح — وإلا الكلمة تختفي أو الشاشة تنهار.
 *
 * اختبار وحدة (JVM) بيقرا ملفات `res` مباشرة، فبيشتغل في CI من غير محاكي.
 */
class LocaleParityTest {

  private val res = File("src/main/res")
  private val namePattern = Regex("""<string\s+name="([^"]+)"""")
  private val placeholderPattern = Regex("""%\d+\$[a-z]|%[a-zA-Z]""")

  private data class Entry(val placeholders: List<String>)

  private fun entries(file: File): Map<String, Entry> =
    namePattern
      .findAll(file.readText())
      .associate { match ->
        // كل مفتاح بياخد لحد قفلة العنصر اللي بعده، عشان نلمّ الوسائط بتاعته.
        val start = match.range.last
        val end =
          file.readText().indexOf("</string>", start)
            .let { if (it < 0) file.readText().length else it }
        val body = file.readText().substring(start, end)
        match.groupValues[1] to Entry(placeholderPattern.findAll(body).map { it.value }.sorted().toList())
      }

  @Test
  fun `every locale has the same string keys and format placeholders as the default`() {
    assertTrue("مجلد الموارد مش موجود: ${res.absolutePath}", res.isDirectory)
    val defaultFile = File(res, "values/strings.xml")
    assertTrue("ملف النصوص الافتراضي مش موجود", defaultFile.isFile)
    val default = entries(defaultFile)
    assertTrue("مفيش نصوص في الملف الافتراضي", default.size > 500)

    val localeFiles =
      res.listFiles { file -> file.isDirectory && file.name.startsWith("values") }
        .orEmpty()
        .map { File(it, "strings.xml") }
        .filter { it.isFile }
        .filter { it.parentFile.name != "values" }

    assertTrue("مفيش ملفات لغات", localeFiles.size >= 10)
    localeFiles.forEach { file ->
      val locale = entries(file)
      val missing = default.keys - locale.keys
      val extra = locale.keys - default.keys
      assertEquals("${file.parentFile.name}: مفاتيح ناقصة", emptySet<String>(), missing)
      assertEquals("${file.parentFile.name}: مفاتيح زيادة", emptySet<String>(), extra)
      default.forEach { (key, expected) ->
        assertEquals(
          "${file.parentFile.name}: وسائط التنسيق مختلفة في $key",
          expected.placeholders,
          locale.getValue(key).placeholders,
        )
      }
    }
  }
}
