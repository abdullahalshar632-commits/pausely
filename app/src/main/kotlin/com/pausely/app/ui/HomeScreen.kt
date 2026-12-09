package com.pausely.app.ui
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import android.content.Context
import androidx.compose.ui.unit.dp
import com.pausely.app.ui.theme.PauselyMotion
import com.pausely.app.ui.theme.PauselySpacing
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.semantics.contentDescription
import com.pausely.app.R
import com.pausely.app.util.arabicDigits
import com.pausely.app.data.AlternativesRepository
import com.pausely.app.data.FocusRepository
import com.pausely.app.data.InstalledAppsRepository
import com.pausely.app.data.RecoveryScore
import com.pausely.app.data.ScreenTimeInsightsRepository
import androidx.core.content.ContextCompat
import com.pausely.app.data.NetworkUsageRepository
import com.pausely.app.data.SecurityRepository
import com.pausely.app.data.AppLocale
import com.pausely.app.data.SettingsRepository
import com.pausely.app.data.SiteUsageRepository
import com.pausely.app.data.UsageRepository
import com.pausely.app.data.WatchedApp
import com.pausely.app.service.MonitorService
import com.pausely.app.service.BrowserWatchService
import com.pausely.app.util.Permissions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlinx.coroutines.withContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue

// تقسيم الجلسات بياخد ألوان الثيم نفسها: إشارة → بني فاتح → كهرماني.
/**
 * ربط الشاشة بالبيانات. كل الأرقام تُحسب من النظام وقت العرض،
 * وتُعاد القراءة عند كل عودة للتطبيق (المستخدم كان بيستخدم تطبيقًا آخر).
 */
@Composable
fun HomeRoute(
  onOpenRecovery: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  val context = LocalContext.current
  val deps = rememberHomeDeps(context)

  var mobileAccess by remember { mutableStateOf(hasMobileAccess(context)) }
  var browserServiceOn by remember { mutableStateOf(false) }
  // الرجوع من شاشة تانية بيعيد تركيب الرئيسية: بنبدأ من آخر لقطة محسوبة
  // بدل فلاش "بنجهّز الأرقام" وزرار بيتغيّر لحظيًا.
  val data = remember { HomeDataState() }
  var tab by remember { mutableStateOf(0) }
  var refreshKey by remember { mutableStateOf(0) }
  val values =
    rememberHomeValues(
      settings = deps.settings,
      security = deps.security,
      siteUsageRepository = deps.siteUsage,
      data = data,
      mobileAccess = mobileAccess,
      browserServiceOn = browserServiceOn,
    )

  LifecycleResumeEffect(values.watched) {
    browserServiceOn = Permissions.hasBrowserService(context)
    // قد تكون الصلاحية مُنحت من إعدادات النظام أثناء غيابنا.
    mobileAccess = hasMobileAccess(context)
    refreshKey++
    onPauseOrDispose { }
  }

  LaunchedEffect(refreshKey, values.watched) {
    val loaded =
      withContext(Dispatchers.IO) { deps.loader.load(values.watched, values.blockEnabled) }
    data.apply(loaded)
  }

  HomeLayout(
    values = values,
    data = data,
    tab = tab,
    onTabChange = { tab = it },
    context = context,
    settings = deps.settings,
    security = deps.security,
    scope = deps.scope,
    onOpenRecovery = onOpenRecovery,
    onOpenSettings = onOpenSettings,
  )
}

/** مستودعات الرئيسية ومُحمّلها، بتتعمل مرة واحدة للشاشة. */
private class HomeDeps(context: Context, val scope: CoroutineScope) {
  val settings = SettingsRepository(context)
  val security = SecurityRepository(context)
  val siteUsage = SiteUsageRepository(context)
  val loader =
    HomeLoader(
      context = context,
      settings = settings,
      usage = UsageRepository(context),
      apps = InstalledAppsRepository(context),
      net = NetworkUsageRepository(context),
      alternatives = AlternativesRepository(context),
      focus = FocusRepository(context),
      insights = ScreenTimeInsightsRepository(context),
    )
}

@Composable
private fun rememberHomeDeps(context: Context): HomeDeps {
  val scope = rememberCoroutineScope()
  return remember(context) { HomeDeps(context, scope) }
}

/** بيانات الموبايل تحتاج READ_PHONE_STATE لحد أندرويد ٩ بس (من ١٠ النظام بيسمح من غيرها). */
private fun hasMobileAccess(context: Context): Boolean =
  android.os.Build.VERSION.SDK_INT > 28 ||
    ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
      PackageManager.PERMISSION_GRANTED

/** قيم الرئيسية المتغيّرة اللي بتتبني من الإعدادات والمستودعات كل recomposition. */
internal class HomeValues(
  val watched: List<WatchedApp>,
  val monitoringOn: Boolean,
  val userName: String,
  val pinSet: Boolean?,
  val blockEnabled: Boolean,
  val userSites: Set<String>,
  val siteRows: List<SiteUsageRow>,
  val mobileAccess: Boolean,
  val browserServiceOn: Boolean,
)

@Composable
private fun rememberHomeValues(
  settings: SettingsRepository,
  security: SecurityRepository,
  siteUsageRepository: SiteUsageRepository,
  data: HomeDataState,
  mobileAccess: Boolean,
  browserServiceOn: Boolean,
): HomeValues {
  val watched by settings.watchedApps.collectAsStateWithLifecycle(initialValue = emptyList())
  // خدمة المراقبة شغالة فعلًا؟ البطاقة دي بتظهر لما تقف — عشان الأرقام توقف
  // من غير ما المستخدم يعرف هو أسوأ من رقم ناقص. الحالة Flow مش قراءة واحدة:
  // الخدمة بتبدأ بعد فتح التطبيق، فالقراءة الواحدة كانت تسيب البطاقة حمراء
  // («الحماية واقفة») والمراقبة شغالة طول الجلسة.
  val serviceRunning by
    MonitorService.runningFlow.collectAsStateWithLifecycle(
      initialValue = MonitorService.isRunning()
    )
  val userName by settings.userName.collectAsStateWithLifecycle(initialValue = "")
  // مفتاح حجب المواقع: إيقافه محمي برقم سري/بصمة.
  val blockEnabled by settings.blockSitesEnabled.collectAsStateWithLifecycle(initialValue = true)
  // مواقع الحجب اليدوية (إضافة/حذف من تبويب المواقع).
  val userSites by settings.userBlockedSites.collectAsStateWithLifecycle(initialValue = emptySet())
  val pinSet by security.pinIsSet.collectAsStateWithLifecycle(initialValue = null as Boolean?)
  val siteUsage by
    siteUsageRepository.todayUsage.collectAsStateWithLifecycle(initialValue = emptyMap())
  // مجموع نت المتصفحات النهارده — بنوزّعه على المواقع بنسبة الوقت (تقديري).
  val siteRows =
    remember(siteUsage, data.browserBytes) { siteRowsOf(siteUsage, data.browserBytes) }

  return HomeValues(
    watched = watched,
    monitoringOn = serviceRunning || watched.isEmpty(),
    userName = userName,
    pinSet = pinSet,
    blockEnabled = blockEnabled,
    userSites = userSites,
    siteRows = siteRows,
    mobileAccess = mobileAccess,
    browserServiceOn = browserServiceOn,
  )
}

/** جسم الرئيسية: الشاشة نفسها وحوارات القفل اللي بتفتح من أزرارها. */
@Composable
private fun HomeLayout(
  values: HomeValues,
  data: HomeDataState,
  tab: Int,
  onTabChange: (Int) -> Unit,
  context: Context,
  settings: SettingsRepository,
  security: SecurityRepository,
  scope: CoroutineScope,
  onOpenRecovery: () -> Unit,
  onOpenSettings: () -> Unit,
) {
  // إجراء واحد معلّق خلف القفل: تعديل الحدود أو إيقاف الحجب. (لو كان لكل واحد
  // مطبوعة بصمة خاصة، ضغطة البصمة في حوار كانت تنفّذ الحوار الآخر.)
  var gateAction by remember { mutableStateOf<HomeGateAction?>(null) }
  var pinError by remember { mutableStateOf<String?>(null) }
  // بوابة مفاتيح المميزات: تفعيل/إيقاف الميزة نفسه محتاج الرقم السري.
  val featureGate = rememberPinGate()
  // حذف موقع مضاف: محمي بالباسورد، زي إيقاف الحجب.
  var pendingRemoveSite by remember { mutableStateOf<String?>(null) }

  Box(modifier = Modifier.fillMaxSize()) {
    HomeScreen(
      tabs =
        homeTabs(
          values = values,
          data = data,
          featureGate = featureGate,
          context = context,
          settings = settings,
          scope = scope,
          onGateRequest = {
            pinError = null
            gateAction = HomeGateAction.DisableBlocking
          },
          onRemoveSiteRequest = { host ->
            pinError = null
            pendingRemoveSite = host
          },
        ),
      userName = values.userName,
      tab = tab,
      onTabChange = onTabChange,
      score = data.score,
      onOpenRecovery = onOpenRecovery,
      onOpenSettings = onOpenSettings,
      monitoringOn = values.monitoringOn,
      onStartMonitoring = { startMonitoring(context) },
    )

    HomeGateDialogs(
      pinSet = values.pinSet,
      pendingRemoveSite = pendingRemoveSite,
      pendingGate = gateAction,
      pinError = pinError,
      featureGate = featureGate,
      security = security,
      onRemoveSite = { host -> settings.removeBlockedSite(host) },
      onApplyGate = {
        if (gateAction == HomeGateAction.DisableBlocking) {
          scope.launch { settings.setBlockSitesEnabled(false) }
        }
        gateAction = null
      },
      onDismissRemoveSite = { pendingRemoveSite = null },
      onDismissGate = { gateAction = null },
      onPinError = { pinError = it },
    )
  }
}

/** يبني تبويبات الرئيسية وأفعالها. */
@Composable
private fun homeTabs(
  values: HomeValues,
  data: HomeDataState,
  featureGate: PinGate,
  context: Context,
  settings: SettingsRepository,
  scope: CoroutineScope,
  onGateRequest: () -> Unit,
  onRemoveSiteRequest: (String) -> Unit,
): HomeTabs =
  HomeTabs(
    watchedRows = data.watchedRows,
    breakdown = data.breakdown,
    allRows = data.allRows,
    siteRows = values.siteRows,
    loading = !data.loadedOnce,
    mobileAccess = values.mobileAccess,
    onRequestMobilePermission = {
      // طلب مباشر برمز ثابت: لانهيار launchers الخاصة بـ Compose (requestCode).
      Permissions.requestRuntimePermission(context, Manifest.permission.READ_PHONE_STATE)
    },
    networkAvailable = data.networkAvailable,
    browserServiceOn = values.browserServiceOn,
    onOpenAccessibilitySettings = { Permissions.openAccessibilitySettings(context) },
    blockEnabled = values.blockEnabled,
    onToggleBlock = {
      if (values.blockEnabled) {
        onGateRequest()
      } else {
        featureGate.request(values.pinSet) { scope.launch { settings.setBlockSitesEnabled(true) } }
      }
    },
    userSites = values.userSites,
    onAddSite = { host -> scope.launch { settings.addBlockedSite(host) } },
    onRemoveSite = { host ->
      when (values.pinSet) {
        true -> onRemoveSiteRequest(host)
        false -> scope.launch { settings.removeBlockedSite(host) }
        null -> Unit
      }
    },
  )

private fun startMonitoring(context: Context) {
  // الحالة بتوصل من الخدمة نفسها عبر `runningFlow`، فمفيش استنى/استطلاع هنا.
  // الفشل مايتسابش صامت: من غيره الزر يبان مكسور والمستخدم مايعرفش ليه.
  runCatching { MonitorService.start(context) }
    .onFailure { android.util.Log.w("HomeScreen", "تعذّر تشغيل المراقبة", it) }
}

/** الإجراءات التي لا تُنفَّذ إلا بعد رقم سري أو بصمة. */
internal enum class HomeGateAction { DisableBlocking }

/** آخر لقطة محسوبة من الرئيسية — تمنع فلاش التحميل عند الرجوع من شاشة تانية. */
private object HomeSnapshotCache {
  var loaded = false
  var watchedRows: List<WatchedUsage> = emptyList()
  var breakdown = UsageRepository.SessionBreakdown(0L, 0L, 0L)
  var allRows: List<OtherAppUsage> = emptyList()
  var networkAvailable = true
  var browserBytes = 0L
  var score: RecoveryScore.Score? = null
}

/**
 * حالة أرقام الرئيسية مع اللقطة المحفوظة.
 *
 * `HomeRoute` بقت تربط الشاشة بالحالة بدل ما تحمل ستة `var` متسلسلين،
 * والتحديث واللقطة بيتكتبوا في مكان واحد فمستحيل يختلفوا.
 */
internal class HomeDataState {
  var watchedRows by mutableStateOf(HomeSnapshotCache.watchedRows)
  var breakdown by mutableStateOf(HomeSnapshotCache.breakdown)
  var allRows by mutableStateOf(HomeSnapshotCache.allRows)
  var loadedOnce by mutableStateOf(HomeSnapshotCache.loaded)
  var networkAvailable by mutableStateOf(HomeSnapshotCache.networkAvailable)
  var browserBytes by mutableStateOf(HomeSnapshotCache.browserBytes)
  var score by mutableStateOf(HomeSnapshotCache.score)

  /** يحفظ نتيجة تحميل جديدة في الحالة وفي اللقطة مع بعض. */
  fun apply(loaded: HomeData) {
    watchedRows = loaded.watchedRows
    breakdown = loaded.breakdown
    allRows = loaded.allRows
    networkAvailable = loaded.networkAvailable
    browserBytes = loaded.browserBytes
    score = loaded.score
    loadedOnce = true
    HomeSnapshotCache.loaded = true
    HomeSnapshotCache.watchedRows = loaded.watchedRows
    HomeSnapshotCache.breakdown = loaded.breakdown
    HomeSnapshotCache.allRows = loaded.allRows
    HomeSnapshotCache.networkAvailable = loaded.networkAvailable
    HomeSnapshotCache.browserBytes = loaded.browserBytes
    HomeSnapshotCache.score = loaded.score
  }
}

/** صفوف تبويب المواقع: نت المتصفح موزّع على المواقع بنسبة وقت كل واحد (تقديري). */
private fun siteRowsOf(
  siteUsage: Map<String, Long>,
  browserBytes: Long,
): List<SiteUsageRow> {
  val totalMillis = siteUsage.values.sum().coerceAtLeast(1L)
  return siteUsage.entries
    .map { entry ->
      SiteUsageRow(
        domain = entry.key,
        millis = entry.value,
        estimatedBytes = browserBytes * entry.value / totalMillis,
      )
    }
    .filter { it.millis > 0 }
    .sortedByDescending { it.millis }
}

/** كل أرقام الرئيسية في نتيجة واحدة — بديل الـ`Triple` المتداخل القديم. */
internal class HomeData(
  val watchedRows: List<WatchedUsage>,
  val breakdown: UsageRepository.SessionBreakdown,
  val allRows: List<OtherAppUsage>,
  val networkAvailable: Boolean,
  val browserBytes: Long,
  val score: RecoveryScore.Score?,
)

/**
 * تحميل أرقام الرئيسية من النظام.
 *
 * خرج من الـcomposable عشان `HomeRoute` تفضل تربط حالة وتتادى شاشة، مش تحمل
 * ستة مصادر بيانات في نفس الدالة. الترتيب والحساب نفسه ما اتغيرش.
 */
internal class HomeLoader(
  private val context: Context,
  private val settings: SettingsRepository,
  private val usage: UsageRepository,
  private val apps: InstalledAppsRepository,
  private val net: NetworkUsageRepository,
  private val alternatives: AlternativesRepository,
  private val focus: FocusRepository,
  private val insights: ScreenTimeInsightsRepository,
) {
  suspend fun load(watched: List<WatchedApp>, blockEnabled: Boolean): HomeData {
    val watchedPackages = watched.map { it.packageName }
    val watchedSet = watchedPackages.toSet()
    val watchedUsage = usage.todayUsageByPackage(watchedSet)
    val labels = apps.labelsFor(watchedPackages)
    val installed = apps.loadLaunchableApps()
    val allUsage = usage.todayUsageByPackage(installed.map { it.packageName }.toSet())
    val network = net.todayUsage(installed.map { it.packageName })
    val hasNetworkHistory = net.hasAnyHistory()
    val browserTraffic =
      net.todayUsage(BrowserWatchService.BROWSER_PACKAGES)
        .values
        .sumOf { it.wifiBytes + it.mobileBytes }

    val watchedResult =
      watched
        .map { app ->
          WatchedUsage(
            packageName = app.packageName,
            label = labels[app.packageName] ?: app.packageName,
            icon = AppIcons.icon(context, app.packageName),
            usedMillis = watchedUsage[app.packageName] ?: 0L,
            limitMinutes = app.limitMinutes,
          )
        }
        // الأكثر استخدامًا الأول، والاسم يفصل عند التساوي.
        .sortedWith(compareByDescending<WatchedUsage> { it.usedMinutes }.thenBy { it.label })

    // «كل التطبيقات»: فقط ما استُخدم فعلًا اليوم، مرتّبًا بالأكثر وقتًا.
    val allResult =
      installed
        .mapNotNull { app ->
          val minutes = roundedMinutes(allUsage[app.packageName] ?: 0L)
          if (minutes <= 0) null
          else
            OtherAppUsage(
              packageName = app.packageName,
              label = app.label,
              icon = AppIcons.icon(context, app.packageName),
              usedMinutes = minutes,
              wifiBytes = network[app.packageName]?.wifiBytes ?: 0L,
              mobileBytes = network[app.packageName]?.mobileBytes ?: 0L,
              recentWifiBytes = network[app.packageName]?.recentWifiBytes ?: 0L,
              recentMobileBytes = network[app.packageName]?.recentMobileBytes ?: 0L,
            )
        }
        .sortedByDescending { it.usedMinutes }

    return HomeData(
      watchedRows = watchedResult,
      breakdown = usage.todaySessionBreakdown(watchedSet),
      allRows = allResult,
      networkAvailable = hasNetworkHistory,
      browserBytes = browserTraffic,
      score = recoveryScore(watched, watchedUsage, allUsage, blockEnabled),
    )
  }

  /**
   * تقييم اليوم — من نفس بيانات اليوم اللي فوق، مش من أرقام مخزّنة.
   *
   * خرج لدالة لوحده عشان `load` تفضل سطر لكل مصدر بيانات، والحساب نفسه له
   * مكان واحد ينقرأ ويتراجع (والتستات بتاعته على `RecoveryScore`).
   */
  private suspend fun recoveryScore(
    watched: List<WatchedApp>,
    watchedUsage: Map<String, Long>,
    allUsage: Map<String, Long>,
    blockEnabled: Boolean,
  ): RecoveryScore.Score? {
    val today = LocalDate.now()
    val focusMinutes =
      runCatching {
          focus.history.first().filter { it.date == today && it.completed }
            .sumOf { it.minutes }
        }
        .getOrDefault(0)
    val blockedAttempts = runCatching { settings.blockedAttemptsToday.first() }.getOrDefault(0)
    // مرجع وقت الشاشة: متوسط الأيام السبعة اللي فاتت (0 = مفيش تاريخ).
    val baselineDaily =
      runCatching { insights.load(days = 7).previousTotalMillis / 7 }
        .getOrDefault(0L)
    val completedActivities =
      runCatching { alternatives.today.first().count { it.completed } }
        .getOrDefault(0)
    return RecoveryScore.calculate(
      RecoveryScore.Input(
        watched = watched,
        usageMillis = watchedUsage,
        screenTimeMillis = allUsage.values.sum(),
        baselineDailyMillis = baselineDaily,
        focusMinutes = focusMinutes,
        blockSitesEnabled = blockEnabled,
        blockedAttempts = blockedAttempts,
        completedActivities = completedActivities,
      )
    )
  }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun HomeScreen(
  tabs: HomeTabs,
  userName: String,
  tab: Int,
  onTabChange: (Int) -> Unit,
  score: RecoveryScore.Score? = null,
  onOpenRecovery: () -> Unit = {},
  onOpenSettings: () -> Unit = {},
  /** خدمة المراقبة شغالة؟ لو لا، بنقولها صريح بدل ما الأرقام تقف بصمت. */
  monitoringOn: Boolean = true,
  onStartMonitoring: () -> Unit = {},
  modifier: Modifier = Modifier,
) {
  // تاريخ النهارده من الجهاز — معلومة حقيقية بتدّي الشاشة سياق.
  val today =
    remember {
      // التاريخ بلغة الواجهة المختارة، مش بلغة الجهاز.
      LocalDate.now().format(
        java.time.format.DateTimeFormatter.ofLocalizedDate(java.time.format.FormatStyle.FULL)
          .withLocale(AppLocale.current.locale)
      )
    }
  // بطاقة التعافي تظهر تلقائيًا أول ما تطبيق مراقَب يوصل لحدّه.
  val recoveryDue = tabs.watchedRows.any { row -> row.isOverLimit }

  Column(modifier = modifier.fillMaxSize().safeDrawingPadding()) {
    LazyColumn(
      modifier = Modifier.weight(1f),
      contentPadding = PaddingValues(horizontal = PauselySpacing.Md, vertical = PauselySpacing.Sm),
    ) {
      item(key = "header", contentType = "header") {
        HomeHeader(
          today = today,
          userName = userName,
          onOpenSettings = onOpenSettings,
          score = score,
          hasWatched = tabs.watchedRows.isNotEmpty(),
          monitoringOn = monitoringOn,
          onStartMonitoring = onStartMonitoring,
          recoveryDue = recoveryDue,
          onOpenRecovery = onOpenRecovery,
        )
      }
      stickyHeader(key = "tabs", contentType = "tabs") {
        Surface(color = MaterialTheme.colorScheme.background) {
          Box(Modifier.padding(vertical = 6.dp)) {
            TabSwitcher(tab = tab, onTabChange = onTabChange)
          }
        }
      }
      item(key = "content", contentType = "content") {
        HomeTabContent(tab = tab, data = tabs)
      }
    }
  }
}

/**
 * حزمة تبويبات الرئيسية: الصفوف والأفعال اللي كل تبويب محتاجها.
 *
 * كلها في كائن واحد عشان `HomeScreen` تاخد بياناتها بدل ما تمرّر ١٦ باراميتر.
 */
internal class HomeTabs(
  val watchedRows: List<WatchedUsage>,
  val breakdown: UsageRepository.SessionBreakdown,
  val allRows: List<OtherAppUsage>,
  val siteRows: List<SiteUsageRow>,
  /** لسه بنقرا البيانات؟ لا نعرض "مفيش تطبيقات" أثناء التحميل. */
  val loading: Boolean,
  val mobileAccess: Boolean,
  val onRequestMobilePermission: () -> Unit,
  /** هل الجهاز بيسجّل استهلاك شبكة أصلًا؟ (لو لا، نوضّح بدل صفر صامت) */
  val networkAvailable: Boolean,
  val browserServiceOn: Boolean,
  val onOpenAccessibilitySettings: () -> Unit,
  val blockEnabled: Boolean,
  val onToggleBlock: () -> Unit,
  val userSites: Set<String>,
  val onAddSite: (String) -> Unit,
  val onRemoveSite: (String) -> Unit,
)

/** رأس الرئيسية: التاريخ، والصلاحية، وحالة الحماية وبطاقة التقييم. */
@Composable
private fun HomeHeader(
  today: String,
  userName: String,
  onOpenSettings: () -> Unit,
  score: RecoveryScore.Score?,
  hasWatched: Boolean,
  monitoringOn: Boolean,
  onStartMonitoring: () -> Unit,
  recoveryDue: Boolean,
  onOpenRecovery: () -> Unit,
) {
  Column {
    Row(verticalAlignment = Alignment.CenterVertically) {
      Column(modifier = Modifier.weight(1f)) {
        // العنوان بيسمّي الفترة مش الشخص: التاريخ هو اللي بيعرّف الشاشة،
        // والاسم موجود في الـavatar.
        Text(
          text = today.arabicDigits(),
          style = MaterialTheme.typography.headlineSmall,
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
          BreathingDot(dotSize = 4.dp, modifier = Modifier.size(12.dp))
          Spacer(Modifier.width(2.dp))
          Text(
            text = stringResource(R.string.home_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
          )
        }
      }
      // الإعدادات بقت ترس واضح في الرأس، والاڤاتار رجع للعرض بس.
      CircleBubble(onClick = onOpenSettings) {
        Icon(
          imageVector = Icons.Rounded.Settings,
          contentDescription = stringResource(R.string.settings_title),
          tint = MaterialTheme.colorScheme.onSurfaceVariant,
          modifier = Modifier.size(20.dp),
        )
      }
      Spacer(Modifier.width(PauselySpacing.Xs))
      CircleBubble {
        Text(
          text = userName.trim().take(1).ifBlank { "•" },
          style = MaterialTheme.typography.titleMedium,
          color = MaterialTheme.colorScheme.onSurface,
        )
      }
    }

    Spacer(Modifier.height(PauselySpacing.Sm))
    // شعرة ضوء بتمر على الفاصل: الحياة الوحيدة في الرأس، والخلفية ساكتة.
    SweepDivider()
    Spacer(Modifier.height(PauselySpacing.Md))
    ScoreCard(score = score)

    // حالة الحماية ظاهرة دايمًا: المستخدم مش المفروض يكتشف بنفسه إنها وقفت.
    if (hasWatched) {
      Spacer(Modifier.height(10.dp))
      ProtectionStatusCard(running = monitoringOn, onStart = onStartMonitoring)
    }

    if (recoveryDue) {
      Spacer(Modifier.height(10.dp))
      RecoveryHomeCard(onOpenRecovery = onOpenRecovery)
    }

    Spacer(Modifier.height(PauselySpacing.Sm))
  }
}

/** دايرة ٤٢dp بحد شعري: ترس الإعدادات وحرف الاسم بنفس الشكل. */
@Composable
private fun CircleBubble(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
  val border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
  if (onClick != null) {
    Surface(
      onClick = onClick,
      shape = CircleShape,
      color = Color.Transparent,
      border = border,
      modifier = Modifier.size(42.dp),
    ) {
      Box(contentAlignment = Alignment.Center) { content() }
    }
  } else {
    Surface(
      shape = CircleShape,
      color = Color.Transparent,
      border = border,
      modifier = Modifier.size(42.dp),
    ) {
      Box(contentAlignment = Alignment.Center) { content() }
    }
  }
}

/** محتوى التبويب المختار؛ الانتقال بينهم تلاشي مش قلب. */
@Composable
private fun HomeTabContent(tab: Int, data: HomeTabs) {
  Column {
    Spacer(Modifier.height(10.dp))
    AnimatedContent(
      targetState = tab,
      transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(140)) },
      label = "homeTab",
    ) { current ->
      HomeTab(tab = current, data = data)
    }
  }
}

/** تبويب واحد كامل — من نفس بيانات الشاشة، بلا قراءة جديدة. */
@Composable
private fun HomeTab(tab: Int, data: HomeTabs) {
  when (tab) {
    0 ->
      WatchedTab(
        watchedRows = data.watchedRows,
        breakdown = data.breakdown,
        loading = data.loading,
      )
    1 ->
      AllAppsTab(
        rows = data.allRows,
        mobileAccess = data.mobileAccess,
        onRequestMobilePermission = data.onRequestMobilePermission,
        networkAvailable = data.networkAvailable,
        loading = data.loading,
      )
    else ->
      SitesTab(
        rows = data.siteRows,
        serviceEnabled = data.browserServiceOn,
        onEnableService = data.onOpenAccessibilitySettings,
        blockEnabled = data.blockEnabled,
        onToggleBlock = data.onToggleBlock,
        userSites = data.userSites,
        onAddSite = data.onAddSite,
        onRemoveSite = data.onRemoveSite,
      )
  }
}
@Composable
private fun TabSwitcher(tab: Int, onTabChange: (Int) -> Unit) {
  Column(Modifier.fillMaxWidth()) {
    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.spacedBy(PauselySpacing.Xs),
    ) {
      listOf(R.string.home_tab_watched, R.string.home_tab_all, R.string.home_tab_sites)
        .forEachIndexed { index, labelRes ->
          val selected = tab == index
          val foreground by
            animateColorAsState(
              if (selected) MaterialTheme.colorScheme.onSurface
              else MaterialTheme.colorScheme.onSurfaceVariant,
              animationSpec = tween(PauselyMotion.Fast, easing = PauselyMotion.Standard),
              label = "tabFg",
            )
          // مؤشّر خط سفلي بيتحرّك بعرض ثابت — أهدى من خلفية مليانة.
          val indicator by
            animateDpAsState(
              targetValue = if (selected) 24.dp else 0.dp,
              animationSpec = tween(PauselyMotion.Base, easing = PauselyMotion.Emphasized),
              label = "tabIndicator",
            )
          Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
              Modifier.weight(1f).clickable { onTabChange(index) }
                .padding(top = PauselySpacing.Xs, bottom = PauselySpacing.Xs),
          ) {
            Text(
              text = stringResource(labelRes),
              style = MaterialTheme.typography.titleSmall,
              fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
              color = foreground,
              maxLines = 1,
            )
            Spacer(Modifier.height(6.dp))
            Box(
              Modifier.height(2.dp).width(indicator)
                .background(MaterialTheme.colorScheme.primary)
            )
          }
        }
    }
    Hairline()
  }
}

@Composable
private fun WatchedTab(
  watchedRows: List<WatchedUsage>,
  breakdown: UsageRepository.SessionBreakdown,
  loading: Boolean = false,
) {
  if (watchedRows.isEmpty() && loading) {
    LoadingHint()
    return
  }
  if (watchedRows.isEmpty()) {
    Column(
      modifier = Modifier.fillMaxWidth().padding(vertical = 36.dp),
      verticalArrangement = Arrangement.Center,
      horizontalAlignment = Alignment.CenterHorizontally,
    ) {
      Text(
        text = stringResource(R.string.home_empty_title),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
      )
      Spacer(Modifier.height(PauselySpacing.Xs))
      Text(
        text = stringResource(R.string.home_empty_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
      )
    }
    return
  }

  Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
    // الإجمالي = مجموع الصفوف المعروضة، عشان الأرقام اللي قدام المستخدم تجمع مع بعضها.
    EnterAnimation(index = 0) {
      BreakdownCard(
        breakdown = breakdown,
        totalMinutes = watchedRows.sumOf { it.usedMinutes },
      )
    }
    Text(
      text = stringResource(R.string.home_watched_header),
      style = MaterialTheme.typography.titleSmall,
      fontWeight = FontWeight.SemiBold,
      modifier = Modifier.padding(top = PauselySpacing.Xxs, bottom = 2.dp),
    )
    watchedRows.forEach { row -> WatchedRowCard(row = row) }
  }
}
