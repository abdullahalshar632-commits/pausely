package com.pausely.app.service

import android.content.Context
import android.content.Intent
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import com.pausely.app.R
import com.pausely.app.data.AlternativesRepository
import com.pausely.app.data.FrictionEvent
import com.pausely.app.data.FrictionLogRepository
import com.pausely.app.data.FrictionOutcome
import com.pausely.app.data.HobbyCatalog
import com.pausely.app.data.InstalledAppsRepository
import com.pausely.app.data.OpenLimitRules
import com.pausely.app.data.OpenLimitSettings
import com.pausely.app.data.ReductionGoal
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.SettingsRepository
import com.pausely.app.data.UrgeReason
import com.pausely.app.data.UrgeReasonRepository
import com.pausely.app.data.ProtectionRules
import com.pausely.app.data.UsefulActivities
import com.pausely.app.data.WatchedApp
import com.pausely.app.util.Permissions
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * مسؤول عن كل النوافذ والإشعارات التابعة للمحرّك: شاشة الاحتكاك، الديتوكس،
 * قفل النوم/القفل الذكي، غطاء التطبيقات المحظورة، وانتظار ما بعد الحد اليومي.
 *
 * الانتقالات (نافذة/إشعار) واحدة لكل نوع، و[deps] بيوصّل القيم الحيّة من الخدمة.
 */
internal class OverlayCoordinator(
  private val context: Context,
  private val ui: Context,
  private val deps: OverlayDeps,
) {
  private val apps = deps.apps
  private val settings = deps.settings
  private val scope: CoroutineScope = deps.scope

  private var presenter: FrictionPresenter? = null

  /** آخر تطبيق ظهرت عليه شاشة الاحتكاك — نسب القرارات اليه في السجل. */
  private var frictionPackage: String? = null

  /** عرض الديتوكس (نافذة أو إشعار) — منفصل عن شاشة الاحتكاك. */
  private var detoxPresenter: DetoxUi? = null

  /** شاشة قفل النوم/القفل الذكي — نفس شكل شاشة الديتوكس بنصوص مختلفة. */
  private var guardPresenter: DetoxPresenter? = null

  /** غطاء التطبيقات المحظورة بالكامل، وفتحه برقم سري فقط. */
  private var appBlockPresenter: AppBlockPresenter? = null

  /** انتظار ما بعد الحد اليومي لفتح التطبيق. */
  private var openLimitPresenter: OpenLimitPresenter? = null

  private var openLimitHandled = false

  /** نفس الحماية في وضع «إشعار فقط» أو لو صلاحية النافذة مش ممنوحة. */
  private var guardNotification: NotificationGuardPresenter? = null
  private var guardTitleRes: Int = 0
  private var guardPackage: String? = null
  private var guardEndsAt: Long = 0L

  /** عرض الاحتكاك محجوز — النبضة ممكن تتكرر قبل ما قراءة عدّاد المرات تخلّص. */
  private var frictionPending = false

  /** رقم «المرة» اللي اتعرض على شاشة الاحتكاك — للرجوع لنفس الرقم لو رجع لنفس التطبيق. */
  private var frictionVisitIndex = 0

  /**
   * الشاشة نزلت لأن المستخدم خرج من التطبيق بس (مفيش قرار). الرجوع لنفس التطبيق
   * يستأنف نفس المرة بدل ما يزوّد الرقم ويعيد تسجيل ظهور جديد.
   */
  private var frictionPausedBySwitch = false

  val frictionShowing: Boolean get() = presenter?.isShowing == true

  /** تغيير طريقة التدخل من الإعدادات: نسقط كل المقدّمين الجاريين فورًا. */
  fun onInterventionModeChanged() {
    hideFriction()
    // نفس القاعدة للديتوكس: تغيير طريقة التدخل لازم يبدّل العرض الجاري.
    detoxPresenter?.let { if (it.isShowing) it.hide() }
    detoxPresenter = null
    hideGuard()
  }

  /** قفل النوم/القفل الذكي بعد ما المستخدم يطفي الحماية التكيفية. */
  fun hideAdaptiveGuard() {
    if (guardTitleRes == R.string.adaptive_overlay_title) hideGuard()
  }

  /** عند بداية/نهاية الديتوكس: نسقط الاحتكاك القديم عشان الديتوكس يظهر. */
  fun hideFrictionIfShowing() {
    if (frictionShowing) hideFriction()
  }

  fun hideDetox() {
    detoxPresenter?.let { if (it.isShowing) it.hide() }
    detoxPresenter = null
  }

  /**
   * قفل بأعلى أولوية (نوم/ذكي/سياق/تمرير). النافذة لو مسموحة ومختارة،
   * وإلا إشعار؛ ولو الاتنين ممنوعين بنسجّل تحذير بدل ما الحماية تمر بصمت.
   */
  fun showGuard(
    packageName: String,
    titleRes: Int,
    endsAt: Long,
    /** وقفة الدرع لازم تحجب التطبيق فعلًا، مش إشعار يتجاهله المستخدم. */
    preferWindow: Boolean = false,
  ) {
    // قفل أعلى أولوية بياخد مكان انتظار الفتح.
    hideOpenLimit()
    val overlayShowing = guardPresenter?.isShowing == true
    val notificationShowing = guardNotification?.isShowing == true
    val next = ProtectionRules.GuardSignature(packageName, titleRes, endsAt)
    val current =
      if (overlayShowing || notificationShowing) {
        ProtectionRules.GuardSignature(guardPackage, guardTitleRes, guardEndsAt)
      } else null
    // الانتقال لتطبيق تاني أو تمديد القفل لازم يعيد بناء الشاشة: قبل كده كان
    // يكفي تطابق نوع القفل، فقفل تطبيق جديد كان يفضل معروضًا باسم القديم.
    if (!ProtectionRules.needsNewGuard(current, next)) return
    hideGuard()

    val canWindow = Permissions.hasOverlay(context)
    // لو المستخدم اختار «إشعار فقط» بس الإشعارات ممنوعة من النظام، النافذة
    // أفضل من الرجوع بصمت لنفس مشكلة «الحماية ما بتعملش حاجة».
    val canNotify =
      Permissions.hasNotifications(context) &&
        NotificationManagerCompat.from(context).areNotificationsEnabled()
    val useWindow = canWindow && (deps.useOverlay() || !canNotify || preferWindow)

    val label = apps.labelsFor(listOf(packageName))[packageName] ?: packageName
    guardTitleRes = titleRes
    guardPackage = packageName
    guardEndsAt = endsAt
    when {
      useWindow -> {
        val nextPresenter =
          DetoxPresenter(
            context = context,
            onGoHome = {
              guardPresenter?.hide()
              guardPresenter = null
              deps.goHome()
            },
          )
        guardPresenter = nextPresenter
        nextPresenter.show(label, endsAt, titleRes)
      }
      canNotify -> {
        val nextPresenter = NotificationGuardPresenter(context)
        guardNotification = nextPresenter
        nextPresenter.show(label, endsAt, titleRes)
      }
      else -> {
        Log.w(TAG, "تعذّر عرض قفل الحماية: لا نافذة ولا إشعارات مسموحة")
        guardTitleRes = 0
        guardPackage = null
        guardEndsAt = 0L
      }
    }
  }

  fun hideGuard() {
    guardPresenter?.let { if (it.isShowing) it.hide() }
    guardPresenter = null
    appBlockPresenter?.hide()
    appBlockPresenter = null
    guardNotification?.hide()
    guardNotification = null
    guardTitleRes = 0
    guardPackage = null
    guardEndsAt = 0L
  }

  /**
   * قفل تطبيق محظور بالكامل. النافذة العائمة هي الأساس؛ لو الصلاحية مش ممنوحة
   * بنعرض إشعارًا فيه زر فتح بالرقم السري بدل ما الحظر يمر بصمت.
   */
  fun showAppBlock(packageName: String) {
    if (appBlockPresenter?.isShowingFor(packageName) == true) return
    hideOpenLimit()
    if (
      guardTitleRes == R.string.blocked_app_title &&
        guardPackage == packageName &&
        guardNotification?.isShowing == true
    ) {
      return
    }
    hideGuard()
    val label = apps.labelsFor(listOf(packageName))[packageName] ?: packageName
    Log.d(TAG, "حظر كامل: $packageName")
    if (Permissions.hasOverlay(context)) {
      val nextPresenter =
        AppBlockPresenter(
          context = context,
          onUnlock = { blocked -> requestBlockedAppUnlock(blocked) },
          onGoHome = { deps.goHome() },
        )
      appBlockPresenter = nextPresenter
      nextPresenter.show(label, packageName)
    } else {
      val nextPresenter = NotificationGuardPresenter(context)
      guardNotification = nextPresenter
      guardTitleRes = R.string.blocked_app_title
      guardPackage = packageName
      guardEndsAt = Long.MAX_VALUE
      nextPresenter.show(label, Long.MAX_VALUE, R.string.blocked_app_title, packageName)
      // مفيش نافذة عائمة: الإشعار لوحده مش كفاية، فنرجّع المستخدم للرئيسية.
      deps.goHome()
    }
  }

  /** يفتح شاشة الرقم السري لفتح تطبيق محظور؛ الفتح المؤقت بيتم بعد التحقق فقط. */
  private fun requestBlockedAppUnlock(packageName: String) {
    appBlockPresenter?.hide()
    appBlockPresenter = null
    guardNotification?.hide()
    guardNotification = null
    guardTitleRes = 0
    guardPackage = null
    guardEndsAt = 0L
    deps.onBlockedUnlock(packageName)
  }

  /** إسقاط شاشة/إشعار الاحتكاك الجاري عشان قفل النوم أو القفل الذكي يظهر مكانه. */
  fun hideFriction() = hideFriction(resumable = false)

  /**
   * [resumable] لما الإسقاط سببه إن المستخدم خرج من التطبيق بس: الشاشة هترجع
   * بنفس «المرة رقم N» من غير ما تحتسب ظهورًا جديدًا.
   */
  private fun hideFriction(resumable: Boolean) {
    if (resumable && frictionShowing) frictionPausedBySwitch = true
    presenter?.let { if (it.isShowing) it.hide() }
    presenter = null
    frictionPending = false
  }

  /**
   * الشاشة مربوطة بتطبيق واحد. لو بقى في المقدمة تطبيق تاني، لازم تنزل فورًا:
   * سايبها كانت بتفضل فوق التطبيق الجديد بنص «مرة رقم ٦» بتاع التطبيق اللي قبله،
   * وبتتراكب مع انتظار حد الفتح فيظهر وكأن التطبيق الجديد خلّص محاولاته.
   */
  fun hideFrictionIfNotFor(foreground: String) {
    if (presenter?.isShowing != true) return
    if (frictionPackage == foreground) return
    hideFriction(resumable = true)
  }

  val detoxShowing: Boolean get() = detoxPresenter?.isShowing == true

  /** غطاء الديتوكس: شاشة تحفيزية بدل التطبيق المشتت — أو إشعار في وضع «إشعار فقط». */
  fun showDetox(packageName: String, detoxUntil: Long) {
    if (detoxPresenter?.isShowing == true) return
    hideOpenLimit()
    val label = apps.labelsFor(listOf(packageName))[packageName] ?: packageName
    Log.d(TAG, "ديتوكس: قفل $packageName")
    val active = detoxPresenter ?: createDetoxPresenter().also { detoxPresenter = it }
    active.show(label, detoxUntil)
  }

  /**
   * نفس قاعدة شاشة الاحتكاك (FR-12): نافذة لو مفعّلة ومسموحة، وإلا إشعار.
   * قبل كده كان الديتوكس بيقف بصمت لما الصلاحية مش موجودة، فما كانش يعمل حاجة
   * في وضع «إشعار فقط» — لا نافذة ولا إشعار.
   */
  private fun createDetoxPresenter(): DetoxUi =
    if (deps.useOverlay() && Permissions.hasOverlay(context)) {
      DetoxPresenter(
        context = context,
        onGoHome = {
          detoxPresenter?.hide()
          detoxPresenter = null
          deps.goHome()
        },
      )
    } else {
      NotificationDetoxPresenter(context)
    }

  /**
   * التحكم في فتح التطبيق: أول دخول بعد ما الحد يخلص يعرض انتظارًا، مدته تتضاعف
   * مع كل محاولة (حتى الحد الأقصى). بيرجع true لو النافذة معروضة/اتعرضت.
   */
  fun checkOpenLimit(foreground: String): Boolean {
    if (!deps.openLimitEnabled()) {
      hideOpenLimit()
      return false
    }
    val limit = deps.openLimits()[foreground] ?: return false
    if (openLimitPresenter?.isShowing == true) return true
    if (openLimitHandled) return false
    openLimitHandled = true
    val used = deps.openCounts()[foreground] ?: 0
    if (!OpenLimitRules.shouldGate(used, limit)) {
      scope.launch { settings.recordOpenLimitOpen(foreground) }
      return false
    }
    val attempt = (deps.openAttempts()[foreground] ?: 0) + 1
    val seconds = OpenLimitRules.delaySeconds(deps.openLimitSettings(), attempt)
    Log.d(TAG, "حد الفتح: $foreground $used/$limit — انتظار ${seconds}s (محاولة $attempt)")
    scope.launch { settings.recordOpenLimitAttempt(foreground) }
    showOpenLimit(foreground, used, limit, seconds)
    return true
  }

  /** دخول جديد للتطبيق يصفّر علامة «اتحسب في الجلسة دي». */
  fun resetOpenLimitHandled() {
    openLimitHandled = false
  }

  private fun showOpenLimit(packageName: String, used: Int, limit: Int, seconds: Int) {
    if (openLimitPresenter?.isShowing == true) return
    if (!Permissions.hasOverlay(context)) {
      // بدون نافذة مفيش عدّاد مرئي، فالرجوع للرئيسية أصدق من انتظار صامت.
      Log.w(TAG, "تعذّر عرض انتظار الفتح: لا صلاحية نافذة")
      deps.goHome()
      return
    }
    val label = apps.labelsFor(listOf(packageName))[packageName] ?: packageName
    val nextPresenter =
      OpenLimitPresenter(
        context = context,
        onGoHome = {
          openLimitPresenter?.hide()
          openLimitPresenter = null
          deps.goHome()
        },
        onAllowed = { allowed ->
          openLimitPresenter?.hide()
          openLimitPresenter = null
          scope.launch { settings.recordOpenLimitOpen(allowed) }
        },
      )
    openLimitPresenter = nextPresenter
    nextPresenter.show(packageName, label, seconds, used, limit)
  }

  fun hideOpenLimit() {
    openLimitPresenter?.let { if (it.isShowing) it.hide() }
    openLimitPresenter = null
  }

  /** شاشة الاحتكاك عند تعدّي الحد اليومي للتطبيق. */
  fun showFriction(watchedApp: WatchedApp, usedMillis: Long) {
    hideOpenLimit()
    // نافذة التطبيق التاني ما تمنعش عرض نافذة التطبيق الجديد: بنسقطها ونبني من جديد.
    if (presenter?.isShowing == true) {
      if (frictionPackage == watchedApp.packageName) return
      hideFriction()
    }
    if (frictionPending) return
    // رجوع لنفس التطبيق بعد خروج بدون قرار: نفس «المرة»، مش مرة جديدة.
    val resumeVisit =
      if (frictionPausedBySwitch && frictionPackage == watchedApp.packageName)
        frictionVisitIndex
      else 0
    Log.d(
      TAG,
      "احتكاك: ${watchedApp.packageName} ${usedMillis / 60_000L}/${watchedApp.limitMinutes} دقيقة",
    )
    frictionPausedBySwitch = false
    frictionPackage = watchedApp.packageName
    frictionPending = true
    val label =
      apps.labelsFor(listOf(watchedApp.packageName))[watchedApp.packageName]
        ?: watchedApp.packageName
    val active = presenter ?: createPresenter()
    presenter = active
    val usedMinutes = (usedMillis / 60_000L).toInt()
    scope.launch {
      // «المرة رقم N» بيُقرأ قبل تسجيل الظهور الحالي: العدّاد في الذاكرة كان
      // بيضيع مع إعادة تشغيل الخدمة، والسجل هو المصدر الموثوق.
      val prior =
        runCatching { deps.frictionLog.shownCount(LocalDate.now(), watchedApp.packageName) }
          .getOrDefault(0)
      // المستخدم خرج للتطبيق التاني وإحنا بنقرأ السجل: ما نسجّلش ظهورًا
      // ولا نعرض شاشة اتلغت أصلًا.
      if (presenter !== active || frictionPackage != watchedApp.packageName) {
        frictionPending = false
        return@launch
      }
      val visit = if (resumeVisit > 0) resumeVisit else prior + 1
      // الظهور بيتسجّل مرة واحدة لكل مرة حقيقية: الرجوع لنفس الشاشة ما يزوّدش
      // عدّاد اليوم ولا يخلّي «المرة رقم ٦» تنزل على تطبيق لسه بيتفتح.
      if (resumeVisit <= 0) {
        logFriction(
          packageName = watchedApp.packageName,
          outcome = FrictionOutcome.Shown,
          usedMinutes = usedMinutes,
          limitMinutes = watchedApp.limitMinutes,
        )
      }
      active.show(
        FrictionRequest(
          packageName = watchedApp.packageName,
          appLabel = label,
          usedMinutes = usedMinutes,
          limitMinutes = watchedApp.limitMinutes,
          goalLine = deps.goal()?.let { ui.getString(it.frictionLineRes) },
          requiresUnlock = deps.pinSet(),
          // البدائل الثابتة + هوايات المستخدم: القرار مش «أكمّل أو أقفل» بس.
          alternatives =
            (UsefulActivities.defaults(ui) + deps.hobbies().map { HobbyCatalog.label(ui, it) })
              .distinct()
              .take(MAX_ALTERNATIVES),
          visitIndex = visit,
        )
      )
      frictionVisitIndex = visit
      frictionPending = false
    }
  }

  /** يُختار مرة واحدة: Overlay إن سمحت الصلاحية، وإلا الإشعار (FR-12). */
  private fun createPresenter(): FrictionPresenter =
    if (deps.useOverlay() && Permissions.hasOverlay(context)) {
      OverlayFrictionPresenter(
        context = context,
        onLock = { packageName, reason ->
          logFriction(packageName, FrictionOutcome.Locked)
          recordUrgeReason(reason)
          deps.goHome()
        },
        onContinue = { packageName, reason -> snooze(packageName, reason) },
        onAlternative = { activity -> chooseAlternative(activity) },
      )
    } else {
      NotificationFrictionPresenter(context)
    }

  /**
   * "كمّل" محمي: لو فيه رقم سري، لا نمدّد من هنا — نفتح شاشة القفل ثم تُنفَّذ
   * التمديد بعد التحقق. بدون رقم سري تعمل كما كانت.
   */
  private fun snooze(packageName: String, reason: String?) {
    // السبب بيتسجل قبل القرار: هو اللي بيغذي المراجعة الأسبوعية بعد كده.
    recordUrgeReason(reason)
    logFriction(packageName, FrictionOutcome.Continued)
    scope.launch {
      val gated = SecurityRepository(context).isPinSet()
      if (gated) {
        presenter?.hide()
        deps.onContinueUnlock(packageName)
      } else {
        settings.snoozeNow(packageName)
        // سلوك متكرر («كمّل» 3 مرات في اليوم) = قفل ذكي تلقائي نص ساعة.
        settings.recordSnoozeDecision(packageName, deps.smartBlockEnabled())
      }
    }
  }

  /** تسجيل سبب الرغبة اللي اختاره المستخدم في شاشة الاحتكاك (لمسة واحدة). */
  private fun recordUrgeReason(reasonId: String?) {
    val reason = UrgeReason.fromId(reasonId) ?: return
    scope.launch { runCatching { deps.urgeReasons.append(reason) } }
  }

  /**
   * اختيار بديل مفيد من شاشة الاحتكاك: نسجّله كـ«مختار» ونرجّع المستخدم للرئيسية.
   * التأكيد إنه خلّصه بيتم من الشاشة الرئيسية، وبعدها يتحسب في التقييم اليومي.
   */
  private fun chooseAlternative(activity: String) {
    logFriction(frictionPackage, FrictionOutcome.Alternative)
    scope.launch { deps.alternatives.choose(activity) }
    deps.goHome()
  }

  /** إسقاط كل النوافذ عند إغلاق الخدمة. */
  fun release() {
    presenter?.hide()
    hideOpenLimit()
    detoxPresenter?.hide()
    guardPresenter?.hide()
    appBlockPresenter?.hide()
    guardNotification?.hide()
  }

  /**
   * كل قرار عند الحد بيتسجل محليًا — منه بتتكوّن نسبة الالتزام (قفل ÷ ظهور)
   * وملخص الأسبوع. الكتابة في coroutine مستقل عشان ما تأخّرش الحلقة أو النافذة.
   */
  private fun logFriction(
    packageName: String?,
    outcome: FrictionOutcome,
    usedMinutes: Int = 0,
    limitMinutes: Int = 0,
  ) {
    val target = packageName ?: return
    scope.launch {
      runCatching {
        deps.frictionLog.append(
          FrictionEvent(
            date = LocalDate.now(),
            packageName = target,
            outcome = outcome,
            usedMinutes = usedMinutes,
            limitMinutes = limitMinutes,
            atMillis = System.currentTimeMillis(),
          )
        )
      }
        .onFailure { Log.w(TAG, "تعذّر تسجيل قرار الاحتكاك", it) }
    }
  }

  companion object {
    private const val TAG = "ScrollFriction"
    private const val MAX_ALTERNATIVES = 10
  }
}

/** القيم الحيّة اللي المنسّق بيقراها من الخدمة. */
internal class OverlayDeps(
  val apps: InstalledAppsRepository,
  val settings: SettingsRepository,
  val frictionLog: FrictionLogRepository,
  val urgeReasons: UrgeReasonRepository,
  val alternatives: AlternativesRepository,
  val scope: CoroutineScope,
  val useOverlay: () -> Boolean,
  val goal: () -> ReductionGoal?,
  val pinSet: () -> Boolean,
  val hobbies: () -> List<String>,
  val smartBlockEnabled: () -> Boolean,
  val openLimitEnabled: () -> Boolean,
  val openLimits: () -> Map<String, Int>,
  val openCounts: () -> Map<String, Int>,
  val openAttempts: () -> Map<String, Int>,
  val openLimitSettings: () -> OpenLimitSettings,
  /** فتح شاشة القفل لطلب «كمّل» (بعد التحقق). */
  val onContinueUnlock: (String) -> Unit,
  /** فتح شاشة الرقم السري لتطبيق محظور. */
  val onBlockedUnlock: (String) -> Unit,
  /** رجوع للرئيسية مع تصفير التطبيق الأمامي. */
  val goHome: () -> Unit,
)
