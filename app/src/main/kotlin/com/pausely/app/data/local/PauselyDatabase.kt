package com.pausely.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * قاعدة بيانات التطبيق المحلية. مكانها داخلي (مش على تخزين مشترك) وبياناتها
 * مش بتتنسخ بأي شكل خارج الجهاز — نفس وعد الخصوصية في `PRIVACY_POLICY.md`.
 */
@Database(entities = [FrictionEventEntity::class], version = 1, exportSchema = true)
abstract class PauselyDatabase : RoomDatabase() {

  abstract fun frictionEvents(): FrictionEventDao

  companion object {
    private const val NAME = "pausely.db"

    @Volatile private var instance: PauselyDatabase? = null

    fun get(context: Context): PauselyDatabase =
      instance
        ?: synchronized(this) {
          instance
            ?: Room.databaseBuilder(context.applicationContext, PauselyDatabase::class.java, NAME)
              // الجدول ده سجل قرارات محلي باحتفاظ ١٢٠ يوم، فإسقاطه عند تغيّر
              // المخطط أرخص بكتير من كراش للمستخدم. أول ما يبقى فيه بيانات
              // المستخدم الأساسية، لازم Migration حقيقية بدل السطر ده.
              .fallbackToDestructiveMigration(true)
              .build()
              .also { instance = it }
        }
  }
}
