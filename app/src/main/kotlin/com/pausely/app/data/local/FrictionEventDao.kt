package com.pausely.app.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

@Dao
interface FrictionEventDao {

  @Insert suspend fun insert(event: FrictionEventEntity): Long

  @Insert suspend fun insertAll(events: List<FrictionEventEntity>)

  /** نطاق تاريخ شامل الطرفين — بيستخدم فهرس اليوم. */
  @Query("SELECT * FROM friction_events WHERE day BETWEEN :from AND :to ORDER BY at_millis")
  suspend fun between(from: String, to: String): List<FrictionEventEntity>

  @Query("DELETE FROM friction_events WHERE day < :keepFrom")
  suspend fun deleteBefore(keepFrom: String): Int

  /**
   * عدد مرات ظهور شاشة الحد لتطبيق في يوم — أساس «المرة رقم N» اللي بيتغيّر كل عرض.
   * بيستخدم نفس فهرس اليوم، فالسؤال رخيص.
   */
  @Query(
    "SELECT COUNT(*) FROM friction_events " +
      "WHERE day = :day AND package_name = :packageName AND outcome = :outcome"
  )
  suspend fun countFor(day: String, packageName: String, outcome: String): Int

  @Query("SELECT COUNT(*) FROM friction_events")
  suspend fun count(): Int
}
