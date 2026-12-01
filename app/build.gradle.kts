plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.kotlin.serialization)
  alias(libs.plugins.hilt.android)
  alias(libs.plugins.androidx.room)
  alias(libs.plugins.ksp)
  alias(libs.plugins.detekt)
  alias(libs.plugins.kover)
}

android {
  namespace = "foo.pilz.bettersober"
  sourceSets["test"].kotlin.directories.add("src/sharedTest/java")
  sourceSets["androidTest"].kotlin.directories.add("src/sharedTest/java")
  buildToolsVersion = "37.0.0"
  // Compose 1.13 (BOM 2026.11) requires the Android 17 QPR1 API level 37.1.
  compileSdk { version = release(37) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "foo.pilz.bettersober"
    minSdk = 31
    targetSdk = 37
    versionCode = 2
    versionName = "1.0.0"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
  }

  room {
    schemaDirectory("$projectDir/schemas")
  }

  lint {
    lintConfig = rootProject.file("config/lint/lint.xml")
    checkReleaseBuilds = true
    // Lint dependencies as well, so reports include issues in libraries we ship.
    checkDependencies = true
    checkTestSources = true
    warningsAsErrors = true
    abortOnError = true
    explainIssues = true
  }

  testOptions {
    // Enables `Robolectric` and the AndroidX test infra against the
    // platform stub. We still set `isReturnDefaultValues = true` so any
    // un-stubbed framework call returns a sensible default rather than
    // throwing — this preserves the behaviour of the existing test
    // suite. New tests that need a real Android runtime should use
    // Robolectric (`@RunWith(RobolectricTestRunner::class)`).
    unitTests {
      isReturnDefaultValues = true
      isIncludeAndroidResources = true
    }
    animationsDisabled = true
  }

  buildTypes {
    debug {
      // Coverage instrumentation for instrumented (connectedAndroidTest)
      // runs is enabled here so Kover can merge JVM + Android coverage.
      enableAndroidTestCoverage = true
    }
    release {
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(
          getDefaultProguardFile("proguard-android-optimize.txt"),
          "proguard-rules.pro",
      )
      ndk.debugSymbolLevel = "FULL"
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
    isCoreLibraryDesugaringEnabled = true
  }
  buildFeatures {
    compose = true
  }

  packaging {
    resources {
      // Several test/runtime dependencies (MockK, Kotlin coroutines, Robolectric, …)
      // ship duplicate license files under META-INF; exclude them so APKs build cleanly.
      excludes +=
          setOf(
              "/META-INF/{AL2.0,LGPL2.1}",
              "/META-INF/LICENSE.md",
              "/META-INF/LICENSE-notice.md",
          )
    }
  }
}

kotlin {
  compilerOptions {
    jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    allWarningsAsErrors.set(true)
    progressiveMode.set(true)
    freeCompilerArgs.addAll(
        "-Xjsr305=strict",
        // Room's KSP codegen emits redundant visibility modifiers and mutable
        // locals; Detekt's RedundantVisibilityModifierRule still checks handwritten code.
        "-Xwarning-level=REDUNDANT_VISIBILITY_MODIFIER:disabled",
        "-Xwarning-level=CAN_BE_VAL:disabled",
    )
  }
}

val testJavaVersion =
    providers.gradleProperty("testJavaVersion").getOrElse(JavaVersion.current().majorVersion)
val testLauncher = javaToolchains.launcherFor {
  languageVersion.set(JavaLanguageVersion.of(testJavaVersion))
}

tasks.withType<Test>().configureEach {
  javaLauncher.set(testLauncher)
  maxParallelForks = 2

  // Defaults stay deterministic; compatibility CI deliberately varies these
  // Gradle inputs, which are also tracked by the test task's up-to-date checks.
  systemProperty("user.timezone", providers.gradleProperty("testTimezone").getOrElse("UTC"))
  systemProperty("user.language", providers.gradleProperty("testLanguage").getOrElse("en"))
  systemProperty("user.country", providers.gradleProperty("testCountry").getOrElse("US"))
  // Send Robolectric's internal log output to stdout so failures show
  // diagnostic context in the test report instead of being swallowed.
  systemProperty("robolectric.logging", "stdout")
  systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2")
  for (name in listOf("https.proxyHost", "https.proxyPort", "http.proxyHost", "http.proxyPort")) {
    providers.systemProperty(name).orNull?.let { systemProperty(name, it) }
  }

  testLogging {
    events("failed", "skipped")
    showStandardStreams = false
  }

  // Allow excluding test patterns from the command line for sharded CI runs:
  //   ./gradlew testDebugUnitTest
  // -PtestExclude=foo.pilz.bettersober.data.*,foo.pilz.bettersober.ui.*
  providers
      .gradleProperty("testExclude")
      .orNull
      ?.split(",")
      ?.map { it.trim() }
      ?.filter { it.isNotEmpty() }
      ?.forEach { filter.excludeTestsMatching(it) }
}

// --- Detekt ---
detekt {
  toolVersion = libs.versions.detekt.get()
  parallel = true
  buildUponDefaultConfig = true
  allRules = false
  config.setFrom(files("$rootDir/config/detekt/detekt.yml"))
  baseline = file("$rootDir/config/detekt/baseline.xml")
  ignoreFailures = false
}

tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
  jvmTarget = "17"
  reports {
    sarif.required.set(true)
    html.required.set(true)
    xml.required.set(true)
    md.required.set(false)
    txt.required.set(false)
  }
}

tasks.withType<io.gitlab.arturbosch.detekt.DetektCreateBaselineTask>().configureEach {
  jvmTarget = "17"
}

// --- Kover (Kotlinx coverage) ---
kover {
  reports {
    filters {
      excludes {
        packages(
            "*.databinding",
            "*.di_*",
            "hilt_aggregated_deps",
            "dagger.hilt.*",
            "*_HiltModules*",
            "*_Factory*",
            "*_MembersInjector*",
        )
        classes(
            "*BuildConfig",
            "*ComposableSingletons*",
            "*\$\$serializer",
            "*Application_HiltComponents*",
        )
        annotatedBy(
            "androidx.compose.runtime.Composable",
            "androidx.compose.ui.tooling.preview.Preview",
            "dagger.Module",
            "dagger.hilt.InstallIn",
        )
      }
    }
    verify {
      rule("Project line coverage") {
        minBound(60)
      }
    }
  }
}

dependencies {
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.activity.compose)
  implementation(platform(libs.androidx.compose.bom))
  implementation(libs.androidx.ui)
  implementation(libs.androidx.ui.graphics)
  implementation(libs.androidx.material3)
  implementation(libs.androidx.material3.adaptive.navigation.suite.android)

  implementation(libs.hilt.android)
  ksp(libs.hilt.android.compiler)

  implementation(libs.androidx.room.runtime)
  ksp(libs.androidx.room.compiler)
  implementation(libs.androidx.room.ktx)

  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.coroutines.android)

  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.hilt.navigation.compose)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.kotlinx.serialization.json)
  implementation(libs.compose)

  implementation(libs.androidx.glance)
  implementation(libs.androidx.glance.appwidget)

  // --- Unit tests (JVM) ---
  testImplementation(libs.junit)
  testImplementation(libs.robolectric)
  testImplementation(platform(libs.androidx.compose.bom))
  testImplementation(libs.androidx.ui.test.junit4)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.androidx.test.core)

  // --- Instrumented tests (on-device) ---
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.test.runner)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.ui.test.junit4)
  androidTestImplementation(libs.kotlinx.coroutines.test)

  debugImplementation(libs.androidx.ui.test.manifest)

  implementation(libs.androidx.biometric)

  coreLibraryDesugaring(libs.android.desugarJdkLibs)
}

configurations.configureEach {
  resolutionStrategy.eachDependency {
    when ("${requested.group}:${requested.name}") {
      "com.google.guava:guava" -> {
        val target =
            if (requested.version?.endsWith("-android") == true) "33.8.0-android" else "33.8.0-jre"
        useVersion(target)
        because("Patch CVE-2026-102554")
      }
      "org.bouncycastle:bcprov-jdk18on",
      "org.bouncycastle:bcpkix-jdk18on",
      "org.bouncycastle:bcutil-jdk18on",
      "org.bouncycastle:bc-jdk18on-bom" -> {
        useVersion("1.87")
        because("Patch CVE-2026-8763, CVE-2026-13506, and CVE-2026-5588")
      }
      "org.freemarker:freemarker" -> {
        useVersion("2.3.35")
        because("Patch CVE-2026-84939")
      }
      "org.bitbucket.b_c:jose4j" -> {
        useVersion("0.9.7")
        because("Patch CVE-2024-29371")
      }
      "org.jdom:jdom2" -> {
        useVersion("2.0.6.1")
        because("Patch CVE-2021-33813")
      }
      "org.apache.commons:commons-lang3" -> {
        useVersion("3.22.0")
        because("Patch CVE-2025-48924")
      }
      "org.apache.httpcomponents:httpclient",
      "org.apache.httpcomponents:httpmime" -> {
        useVersion("4.5.14")
        because("Patch CVE-2020-13956")
      }
      "org.jetbrains.kotlin:kotlin-gradle-plugin",
      "org.jetbrains.kotlin:kotlin-gradle-plugins-bom" -> {
        useVersion("2.4.21")
        because("Patch CVE-2026-53914")
      }
    }
  }
}
