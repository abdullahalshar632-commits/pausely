package com.pausely.app

import android.app.Application
import com.pausely.app.util.CrashLog

/**
 * نقطة الدخول. مفيش أي تهيئة شبكية هنا: كل اللي بيحصل إن كاتب الكراش المحلي
 * بيتثبّت قبل أي شاشة، عشان لو التطبيق وقع قبل ما المستخدم يوصل للتشخيص
 * تفضل عندنا آخر خطأ.
 */
class PauselyApp : Application() {
  override fun onCreate() {
    super.onCreate()
    CrashLog.install(this)
  }
}
