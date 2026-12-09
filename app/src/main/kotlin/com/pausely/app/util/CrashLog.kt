package com.pausely.app.util

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * كراش لوج محلي بالكامل: آخر كراش بيتكتب في `filesDir` ومش بيتبعت لأي مكان.
 *
 * ليه محلي ومش خدمة تتبّع؟ التطبيق بيبيع الخصوصية كقيمة أساسية، وأي رفع تلقائي
 * كان بيهدم الوعد ده. اللي بيفتح الباب هو المستخدم بنفسه: سطر «آخر كراش» في
 * تقرير التشخيص، والمشاركة اليدوية.
 */
object CrashLog {

  private const val FILE_NAME = "crash-last.txt"
  private const val MAX_FRAMES = 40
  private const val MAX_MESSAGE = 200

  /** بيثبّت الـhandler قبل أي حاجة تانية في [Application.onCreate]. */
  fun install(context: Context) {
    val appContext = context.applicationContext
    val previous = Thread.getDefaultUncaughtExceptionHandler()
    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
      runCatching { write(appContext, error) }
      // السلوك الأصلي (إغلاق التطبيق + حوار النظام) لازم يفضل زي ما هو.
      previous?.uncaughtException(thread, error)
    }
  }

  fun write(context: Context, error: Throwable) {
    runCatching { file(context).writeText(format(System.currentTimeMillis(), error)) }
  }

  /** نص مختصر ومقروء: الوقت، نوع الخطأ، رسالته، وأول [MAX_FRAMES] إطار. */
  fun format(timestamp: Long, error: Throwable): String = buildString {
    val moment = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(timestamp))
    appendLine("time=$moment")
    appendLine("type=${error.javaClass.name}")
    error.message?.take(MAX_MESSAGE)?.replace('\n', ' ')?.let { appendLine("message=$it") }
    appendLine()
    appendLine(
      error.stackTraceToString().lineSequence().take(MAX_FRAMES).joinToString("\n"),
    )
  }

  /**
   * سطر واحد لتقرير التشخيص: النوع والوقت بس — من غير مسارات ولا ستاك تريس،
   * عشان التقرير يفضل خالي من أي تفاصيل تخص الجهاز.
   */
  fun summarize(raw: String?): String {
    val lines = raw?.lineSequence()?.filter { it.isNotBlank() }?.toList() ?: return "none"
    val moment = lines.firstOrNull { it.startsWith("time=") }?.removePrefix("time=") ?: return "none"
    val type =
      lines.firstOrNull { it.startsWith("type=") }?.removePrefix("type=") ?: return "none"
    return "$moment $type"
  }

  /** ملخص آخر كراش محفوظ، أو `none` لو مفيش. */
  fun lastSummary(context: Context): String =
    summarize(runCatching { file(context).readText() }.getOrNull())

  private fun file(context: Context) = File(context.filesDir, FILE_NAME)
}
