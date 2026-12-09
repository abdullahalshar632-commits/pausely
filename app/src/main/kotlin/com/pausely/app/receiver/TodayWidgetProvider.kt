package com.pausely.app.receiver

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.util.Log
import android.widget.RemoteViews
import com.pausely.app.MainActivity
import com.pausely.app.R
import com.pausely.app.data.AppLocale
import com.pausely.app.data.SettingsRepository
import com.pausely.app.data.UsageRepository
import com.pausely.app.util.arabicDigits
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * ودجت الشاشة الرئيسية: «دقايق النهارده من الحد» من غير ما المستخدم يفتح التطبيق.
 *
 * الأرقام بتتقرأ من نفس مصدر الخدمة (`UsageRepository` + `SettingsRepository`)،
 * فمفيش نسخة ثانية من الحقيقة ممكن تتخالف مع الشاشة.
 */
class TodayWidgetProvider : AppWidgetProvider() {

  override fun onUpdate(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
  ) {
    val pending = goAsync()
    val appContext = context.applicationContext
    scope.launch {
      try {
        val views = buildViews(appContext)
        appWidgetIds.forEach { id -> appWidgetManager.updateAppWidget(id, views) }
      } catch (error: Exception) {
        Log.w(TAG, "تعذّر تحديث الودجت", error)
      } finally {
        pending.finish()
      }
    }
  }

  companion object {
    private const val TAG = "ScrollFriction"

    /** نفس النطاق المشترك بين كل استدعاءات التحديث — ودجت واحد لكل الجهاز. */
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** يُنادى من الخدمة بعد كل تحديث للإشعار الدائم. */
    fun update(context: Context) {
      val appContext = context.applicationContext
      val manager = AppWidgetManager.getInstance(appContext)
      val ids = manager.getAppWidgetIds(ComponentName(appContext, TodayWidgetProvider::class.java))
      if (ids.isEmpty()) return
      scope.launch {
        runCatching {
          val views = buildViews(appContext)
          ids.forEach { id -> manager.updateAppWidget(id, views) }
        }
          .onFailure { Log.w(TAG, "تعذّر تحديث الودجت", it) }
      }
    }

    private suspend fun buildViews(context: Context): RemoteViews =
      withContext(Dispatchers.IO) {
        val ui = AppLocale.localized(context)
        val settings = SettingsRepository(context)
        val watched = settings.watchedApps.first()
        val views = RemoteViews(context.packageName, R.layout.widget_today)
        val openApp =
          PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java)
              .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
          )
        views.setOnClickPendingIntent(R.id.widget_root, openApp)
        views.setTextViewText(R.id.widget_title, ui.getString(R.string.widget_today_title))
        if (watched.isEmpty()) {
          views.setTextViewText(R.id.widget_value, ui.getString(R.string.widget_today_idle))
        } else {
          val packages = watched.map { it.packageName }.toSet()
          val used =
            (UsageRepository(context).todayUsageByPackage(packages).values.sum() / 60_000L).toInt()
          val limit = watched.sumOf { it.limitMinutes }
          views.setTextViewText(
            R.id.widget_value,
            ui.getString(
              R.string.widget_today_minutes,
              used.arabicDigits(),
              limit.arabicDigits(),
            ),
          )
        }
        views.setTextViewText(R.id.widget_hint, ui.getString(R.string.widget_today_desc))
        views
      }
  }
}
