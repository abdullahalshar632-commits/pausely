package com.pausely.app.service

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.pausely.app.MainActivity
import com.pausely.app.R
import com.pausely.app.data.AppLocale

/**
 * بلاطة Quick Settings: طريق سريع للتطبيق (وضع المراقبة ظاهر في حالة البلاطة).
 * البلاطة بتفتح الشاشة الرئيسية بس — التشغيل/الإيقاف يفضل من التطبيق نفسه
 * عشان ما حدش يوقف الحماية بالغلط من درج الإشعارات.
 */
class TodayTileService : TileService() {

  override fun onStartListening() {
    super.onStartListening()
    val tile = qsTile ?: return
    val ui = AppLocale.localized(this)
    val running = MonitorService.isRunning()
    tile.label = ui.getString(R.string.tile_label)
    tile.state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
    tile.contentDescription =
      ui.getString(if (running) R.string.tile_state_running else R.string.tile_state_stopped)
    tile.updateTile()
  }

  @SuppressLint("StartActivityAndCollapseDeprecated")
  override fun onClick() {
    super.onClick()
    val intent =
      Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
      startActivityAndCollapse(
        PendingIntent.getActivity(
          this,
          0,
          intent,
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
      )
    } else {
      // نسخة PendingIntent من الـAPI ده اتضافت في أندرويد ١٤ بس، فالأجهزة الأقدم
      // لازم تستخدم النسخة القديمة — وهي مش مهجورة هناك أصلًا.
      @Suppress("DEPRECATION") startActivityAndCollapse(intent)
    }
  }
}
