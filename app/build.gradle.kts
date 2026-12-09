import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
  alias(libs.plugins.ksp)
  alias(libs.plugins.detekt)
  alias(libs.plugins.roborazzi)
}

// تحليل ستاتيك خفيف فوق lint: بيشوف مشاكل ما بيشوفهاش الـlint (كود ميت، تعقيد،
// استثناءات مبلوعة). الـbaseline بيخزّن القديم، فأي مشكلة جديدة بتفشّل البناء.
detekt {
  buildUponDefaultConfig = true
  config.setFrom(rootProject.file("config/detekt/detekt.yml"))
  baseline = file("$projectDir/detekt-baseline.xml")
}

tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
  // ملفات التوليد مش كودنا.
  exclude("**/build/**")
  jvmTarget = "17"
}

// مخططات Room تتولّد في مجلد schemas عشان أي تغيير في الجداول يبان في الـdiff.
ksp { arg("room.schemaLocation", "$projectDir/schemas") }

// مفتاح الإصدار محلي ومش بيتحفظ في Git؛ لو الملف مش موجود، نسخة release تطلع غير موقعة.
val releaseKeystoreFile = rootProject.file("keystore.properties")
val releaseKeystore =
  Properties().apply {
    if (releaseKeystoreFile.exists()) releaseKeystoreFile.inputStream().use { load(it) }
  }

android {
  namespace = "com.pausely.app"
  compileSdk = 37
  defaultConfig {
    applicationId = "com.pausely.app"
    minSdk = 26
    targetSdk = 37
    versionCode = 2
    versionName = "1.1"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  signingConfigs {
    if (releaseKeystoreFile.exists()) {
      create("release") {
        storeFile = rootProject.file(releaseKeystore.getProperty("storeFile"))
        storePassword = releaseKeystore.getProperty("storePassword")
        keyAlias = releaseKeystore.getProperty("keyAlias")
        keyPassword = releaseKeystore.getProperty("keyPassword")
        // minSdk = 26، فأندرويد ٧ وما بعده يقبل v2؛ v3 بيدعم تدوير المفتاح من أندرويد ٩.
        enableV2Signing = true
        enableV3Signing = true
      }
    }
  }

  buildTypes {
    release {
      // R8: تصغير الكود وحذف الموارد غير المستخدمة — أهم مكسب في الحجم والبدء.
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfigs.findByName("release")?.let { signingConfig = it }
    }
    // نسخة مخصصة لقياس الأداء (macrobenchmark): زي release في السلوك، لكن موقعة
    // بمفتاح debug عشان تتثبت على الجهاز، ومن غير تصغير عشان القياس يبقى ثابت.
    create("benchmark") {
      initWith(buildTypes.getByName("release"))
      matchingFallbacks += listOf("release")
      signingConfig = signingConfigs.getByName("debug")
      isDebuggable = false
      isMinifyEnabled = false
      isShrinkResources = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  buildFeatures {
    compose = true
    aidl = false
    buildConfig = false
    shaders = false
  }

  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

kotlin {
  jvmToolchain(17)
}

// تقارير ثبات الأنواع للـCompose compiler: بتقول أي كلاس «غير مستقر» بيكسر التخطي.
composeCompiler {
  includeSourceInformation = true
  reportsDestination = layout.buildDirectory.dir("compose_reports")
  metricsDestination = layout.buildDirectory.dir("compose_metrics")
  // java.time قيم ثابتة: تعليمها هنا بيخلّي الشاشات اللي بتستقبل تاريخ تتخطى
  // إعادة التركيب بدل ما تتعامل معاها كأنها غير مستقرة.
  stabilityConfigurationFiles.add(layout.projectDirectory.file("compose_stability_config.conf"))
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  // Core Android dependencies
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)

  // Arch Components
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)

  // Compose
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.compose.material3)
  implementation("androidx.compose.material:material-icons-extended")
  // Tooling
  debugImplementation(libs.androidx.compose.ui.tooling)
  // Instrumented tests
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  debugImplementation(libs.androidx.compose.ui.test.manifest)

  // Local tests: jUnit, coroutines, Android runner
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  // لقطات شاشة على الـJVM: بترسم شاشة الاحتكاك فعليًا وتقارنها بمرجع محفوظ.
  testImplementation(libs.robolectric)
  testImplementation(libs.roborazzi.core)
  testImplementation(libs.roborazzi.junit.rule)

  // Instrumented tests: jUnit rules and runners
  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.kotlinx.coroutines.test)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.test.espresso.core)
  // لمس النوافذ العائمة (شاشة الاحتكاك) اللي بترسم بـViews بره شجرة الـCompose.
  androidTestImplementation(libs.androidx.test.uiautomator)

  // DataStore (إعدادات المستخدم: التطبيقات المراقَبة، الحدود، حالة التهيئة)
  implementation(libs.androidx.datastore.preferences)
  // سجل أحداث الاحتكاك: استعلامات بالتاريخ والحزمة بدل ملف نصي واحد.
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.room.ktx)
  ksp(libs.androidx.room.compiler)

  // قفل الإعدادات الحساسة بالبصمة/الوجه (مع رقم سري كبديل)
  implementation(libs.androidx.biometric)

  // تركيب Baseline Profile على الأجهزة من أندرويد ٨ وأقدم (ومتابعة إعادة الترجمة)
  implementation(libs.androidx.profileinstaller)

  // تسريب الذاكرة: نسخة debug بس — مش بتتنزل للمستخدم.
  debugImplementation(libs.leakcanary.android)
}

android {
  testOptions {
    unitTests {
      // Robolectric بيقرأ موارد المشروع الحقيقية (نصوص الـ١٤ لغة والثيمات).
      isIncludeAndroidResources = true
    }
  }
}

// لقطات الشاشة بتتشغّل بالطلب بس: المرجع البصري اتسجّل على Windows، وأي مفسّر
// رسومات مختلف (Linux في CI) بيغيّر البكسل شوية. للتشغيل:
//   ./gradlew :app:testDebugUnitTest -Pscreenshots            (تحقق)
//   ./gradlew :app:testDebugUnitTest -Pscreenshots -Proborazzi.test.record=true   (تسجيل)
val runScreenshots = project.hasProperty("screenshots")
tasks.withType<Test>().configureEach {
  if (!runScreenshots) filter { excludeTestsMatching("*FrictionOverlayScreenshotTest") }
}
