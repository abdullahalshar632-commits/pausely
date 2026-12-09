package com.pausely.app.service

import android.app.Activity
import android.content.Intent
import android.os.Bundle

/**
 * نشاط بلا واجهة: يرجّع المستخدم للشاشة الرئيسية ويقفل نفسه.
 *
 * لماذا نشاط؟ لأن بدء نشاط HOME من خدمة/مُستقبِل في الخلفية محظور على أندرويد 10+،
 * لكن PendingIntent من إشعار إلى نشاط مسموح — والنشاط نفسه في المقدمة يستطيع ذلك.
 */
class LockActivity : Activity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    runCatching {
      startActivity(
        Intent(Intent.ACTION_MAIN)
          .addCategory(Intent.CATEGORY_HOME)
          .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      )
    }
    finish()
  }
}
