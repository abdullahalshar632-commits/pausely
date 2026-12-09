package com.pausely.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import java.io.File

/** نسخة واحدة لكل اسم ملف: مصنع الـDataStore مش آمن لو اتنادى أكتر من مرة بنفس الملف. */
private val stores = HashMap<String, DataStore<Preferences>>()

/**
 * ملف تفضيلات بيستحمل التلف بدل ما يوقّع التطبيق.
 *
 * الـ`preferencesDataStore` الافتراضي بيرمي `CorruptionException` عند أول قراءة
 * لو الملف اتقطع أو اتكتب ناقص (انقطاع كتابة، نسخة احتياطية ناقصة، نقل بين
 * أجهزة). الاستثناء ده كان بيوصل لـ`BootReceiver` فيقع التطبيق عند كل إقلاع
 * ومفيش طريقة للمستخدم يرجّعه غير مسح البيانات. هنا بنستبدل الملف التالف
 * بالافتراضي ونكمّل: أخف ضرر من كراش متكرر.
 */
internal fun preferencesStore(context: Context, name: String): DataStore<Preferences> =
  synchronized(stores) {
    stores.getOrPut(name) {
      val files = context.applicationContext.filesDir
      PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        produceFile = { File(files, "datastore/$name.preferences_pb") },
      )
    }
  }
