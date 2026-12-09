package com.pausely.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.pausely.app.data.FrictionEvent
import com.pausely.app.data.FrictionOutcome
import java.time.LocalDate

/**
 * صف واحد في سجل الاحتكاك. اليوم مخزّن كنص `yyyy-MM-dd` (قابل للفهرسة والمقارنة
 * النصية زي التاريخ) لأن SQLite مفيهوش نوع تاريخ، وده بيخلي الاستعلام بنطاق
 * تاريخ بسيط وبيفهرس.
 */
@Entity(tableName = "friction_events", indices = [Index("day")])
data class FrictionEventEntity(
  @PrimaryKey(autoGenerate = true) val id: Long = 0L,
  @ColumnInfo(name = "day") val day: String,
  @ColumnInfo(name = "package_name") val packageName: String,
  @ColumnInfo(name = "outcome") val outcome: String,
  @ColumnInfo(name = "used_minutes") val usedMinutes: Int,
  @ColumnInfo(name = "limit_minutes") val limitMinutes: Int,
  @ColumnInfo(name = "at_millis") val atMillis: Long,
)

fun FrictionEvent.toEntity(): FrictionEventEntity =
  FrictionEventEntity(
    day = date.toString(),
    packageName = packageName,
    outcome = outcome.code,
    usedMinutes = usedMinutes,
    limitMinutes = limitMinutes,
    atMillis = atMillis,
  )

/** الصفوف اللي كودها غير معروف بتتخطّى بدل ما تُسقط الاستعلام كله. */
fun FrictionEventEntity.toModel(): FrictionEvent? {
  val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return null
  val parsedOutcome = FrictionOutcome.fromCode(outcome) ?: return null
  return FrictionEvent(
    date = date,
    packageName = packageName,
    outcome = parsedOutcome,
    usedMinutes = usedMinutes,
    limitMinutes = limitMinutes,
    atMillis = atMillis,
  )
}
