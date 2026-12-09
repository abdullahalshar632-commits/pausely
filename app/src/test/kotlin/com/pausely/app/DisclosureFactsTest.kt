package com.pausely.app

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * إفصاح DNS: الرقم اللي بيظهر للمستخدم جزء من الالتزام (مع جوجل ومع مستخدم
 * التطبيق)، ولازم يكون موجود في **كل لغة**، مش في العربي والإنجليزي بس.
 *
 * `LocaleParityTest` بيتحقق من وجود المفاتيح ووسائط التنسيق — يعني ترجمة قديمة
 * اتبعتت من غير ما حد يلمسها بتفضل «خضراء» وهي بتقول للمستخدم نصف الحقيقة. ده
 * اللي حصل فعلًا: الإفصاح اتضاف في ٤ ملفات و٧ لغات فضلت بنص قديم لحد ما الاختبار
 * ده اتكتب.
 */
class DisclosureFactsTest {

  private val res = File("src/main/res")

  private fun stringValue(localeDir: File, name: String): String? {
    val text = File(localeDir, "strings.xml").readText()
    return Regex("""<string\s+name="$name"[^>]*>(.*?)</string>""", RegexOption.DOT_MATCHES_ALL)
      .find(text)
      ?.groupValues
      ?.get(1)
  }

  private fun localeDirs(): List<File> =
    res
      .listFiles { file -> file.isDirectory && file.name.startsWith("values") }
      .orEmpty()
      .filter { File(it, "strings.xml").isFile }
      .sortedBy { it.name }

  @Test
  fun `every locale names the public DNS resolver on the DNS protection card`() {
    val dirs = localeDirs()
    assertTrue("مجلد الموارد مش موجود: ${res.absolutePath}", dirs.size >= 10)
    dirs.forEach { dir ->
      val body = stringValue(dir, "advanced_dns_body")
      assertTrue("${dir.name}: مفيش نص advanced_dns_body", body != null)
      assertTrue(
        "${dir.name}: إفصاح DNS لازم يذكر خادم DNS العام 1.1.1.1",
        body.orEmpty().contains("1.1.1.1"),
      )
    }
  }
}
