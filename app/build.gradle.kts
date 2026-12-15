// Imported rather than fully qualified: inside a Gradle Kotlin DSL script `java` resolves to
// the JavaPluginExtension accessor, which shadows the java.* package and makes
// `java.util.Properties()` fail to compile. Used by the release signing block below.
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
    alias(libs.plugins.detekt)
    alias(libs.plugins.ktlint)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.androidx.baselineprofile)
}

// ---------------------------------------------------------------------------------------------
// Version derivation. The counterpart to this block is .github/workflows/release.yml, which
// creates the `v*` tags this reads.
//
// NOTHING here is hand-edited per release, and no bot ever commits a version bump back to master.
// Both numbers are derived from git, which is already the source of truth for what a build IS:
//
//   versionCode -- commits reachable from HEAD. Play Store's only requirement is that this be
//                  strictly increasing, and commit count on master is exactly that. It also cannot
//                  drift out of sync with the code the way a hand-edited literal can.
//   versionName -- the nearest `v*` tag with its `v` stripped. Exactly on a tag gives "1.1.0";
//                  three commits past it gives "1.1.0-3-gab12f4d", so a build that is NOT the
//                  release is obvious from the About screen instead of lying about its identity.
//
// The fallbacks below are load-bearing, not defensive padding. `providers.exec` is used rather
// than the older `exec {}` / ByteArrayOutputStream idiom because only the provider form is
// configuration-cache compatible. The cache is still opt-in on this project, but writing the
// incompatible form now would quietly make enabling it a breaking change later.
//
// A SHALLOW clone yields a commit count of 1, which is why the count is only accepted when it
// exceeds the fallback -- CI must check out with `fetch-depth: 0` (see build.yml) or it silently
// gets the fallback rather than a wrong, non-monotonic number.
// ---------------------------------------------------------------------------------------------

// Last hand-managed values, kept as the floor for git-less builds (source zip, shallow CI clone,
// a fresh clone with no `v*` tag yet). release.yml parses fallbackVersionName to seed the first
// tag, so these two names are referenced from outside this file -- do not rename them casually.
// Version code 264 was consumed in Google Play Console at commit 264; versionCodeOffset = 1 keeps
// both uncommitted local builds (265) and the next commit (266+) strictly above 264.
val fallbackVersionCode = 265
val fallbackVersionName = "1.0.1"
val versionCodeOffset = 1

fun git(vararg args: String): String? =
    runCatching {
        val output =
            providers.exec {
                commandLine("git", *args)
                isIgnoreExitValue = true
            }
        // Split across locals rather than one long chain: ktlint's chain-method-continuation
        // rule forces a multiline chain at 4+ operators, and the wrapped form reads worse here.
        val exitValue = output.result.get().exitValue
        if (exitValue != 0) return@runCatching null
        val text = output.standardOutput.asText.get()
        text.trim().ifEmpty { null }
    }.getOrNull()

// `--match v[0-9]*` deliberately ignores the two legacy tags (`fastbeatv0`, `FastBeatV1`): they
// are not semver and describing against them would produce a nonsense versionName.
val derivedVersionName: String =
    git("describe", "--tags", "--match", "v[0-9]*", "--abbrev=7", "--dirty")
        ?.removePrefix("v")
        ?: fallbackVersionName

val commitCount: Int? = git("rev-list", "--count", "HEAD")?.toIntOrNull()
val derivedVersionCode: Int =
    commitCount
        ?.takeIf { it > 1 }
        ?.let { maxOf(it + versionCodeOffset, fallbackVersionCode) }
        ?: fallbackVersionCode

// ---------------------------------------------------------------------------------------------
// Release signing.
//
// WHY THIS EXISTS: `assembleRelease` produced FastBeat-release-unsigned.apk. An unsigned APK
// cannot be installed on any device and cannot be uploaded to Play, so the release variant -- the
// only one that ships -- had no path to a usable artifact. Everything else in this file was
// release-ready; this was the missing last step.
//
// Credentials resolve from two places, in order, and NEVER from a committed file:
//   1. keystore.properties in the repo root -- gitignored, alongside local.properties. The
//      maintainer's local path.
//   2. FASTBEAT_KEYSTORE_FILE / _PASSWORD, FASTBEAT_KEY_ALIAS / _PASSWORD environment variables.
//      The CI path, fed from repository secrets.
//
// If neither resolves the release build still SUCCEEDS, unsigned. That is deliberate: a fork, or a
// CI run without secrets, must still be able to prove the release variant compiles and survives R8
// -- which is the whole reason release is now built in CI at all. What it must not do is fail
// SILENTLY, so packageRelease prints why the artifact is unsigned. An unsigned APK is then a
// logged decision, not a discovery made while trying to install it.
//
// `providers.environmentVariable` rather than `System.getenv` for the same configuration-cache
// reason documented on the version block above.
// ---------------------------------------------------------------------------------------------

val keystorePropertiesFile = rootProject.file("keystore.properties")

// Property name in keystore.properties -> environment variable carrying the same value in CI.
val signingKeys =
    mapOf(
        "storeFile" to "FASTBEAT_KEYSTORE_FILE",
        "storePassword" to "FASTBEAT_KEYSTORE_PASSWORD",
        "keyAlias" to "FASTBEAT_KEY_ALIAS",
        "keyPassword" to "FASTBEAT_KEY_PASSWORD",
    )

val releaseSigning: Map<String, String>? =
    run {
        // All four values or none. A half-filled configuration is a mistake worth reporting, not a
        // fallback worth silently accepting -- it fails much later, at signing, with a worse message.
        fun complete(values: Map<String, String?>): Map<String, String>? =
            values
                .mapValues { (_, value) -> value?.trim().orEmpty() }
                .takeIf { trimmed -> trimmed.values.none(String::isEmpty) }

        val fromFile =
            if (keystorePropertiesFile.exists()) {
                val props = Properties()
                keystorePropertiesFile.inputStream().use { props.load(it) }
                complete(signingKeys.keys.associateWith { props.getProperty(it) })
                    ?: run {
                        logger.warn(
                            "keystore.properties is present but incomplete (needs " +
                                signingKeys.keys.joinToString() + "); falling back to the environment.",
                        )
                        null
                    }
            } else {
                null
            }

        fromFile
            ?: complete(signingKeys.mapValues { (_, name) -> providers.environmentVariable(name).orNull })
    }

android {
    namespace = "com.local.offlinemediaplayer"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.local.offlinemediaplayer"
        minSdk = 26
        targetSdk = 36
        versionCode = derivedVersionCode
        versionName = derivedVersionName

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        // Created only when credentials actually resolved. buildTypes.release below uses
        // findByName, so its absence degrades to an unsigned build rather than a configuration
        // failure -- see the rationale above.
        releaseSigning?.let { credentials ->
            create("release") {
                // rootProject.file() leaves an absolute path alone and resolves a relative one
                // against the repo root, so keystore.properties may use either form.
                storeFile = rootProject.file(credentials.getValue("storeFile"))
                storePassword = credentials.getValue("storePassword")
                keyAlias = credentials.getValue("keyAlias")
                keyPassword = credentials.getValue("keyPassword")
                // minSdk is 26, and v2 signing covers API 24+. The v1 (JAR) scheme adds nothing
                // here and is the slower, weaker verification path.
                enableV1Signing = false
                enableV2Signing = true
                enableV3Signing = true
            }
        }
    }

    buildTypes {
        release {
            // null when no credentials resolved -> unsigned APK, reported by the doFirst below.
            signingConfig = signingConfigs.findByName("release")

            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        compose = true
    }

    // Room exports its schema JSON to $projectDir/schemas (see the ksp {} block below).
    // MigrationTestHelper reads those files from the instrumentation APK's *assets* at runtime, so
    // the directory must be packaged into the androidTest APK explicitly -- Room does not do this
    // for you. Without it a migration test fails at runtime with "Cannot find the schema file",
    // which reads like a migration bug when it is really a build-config bug. Hence P3-A exists as
    // a separate task from P3-D.
    // NOTE: `sourceSets` belongs to the android {} (ApplicationExtension) block. The `base {}` and
    // `ksp {}` blocks in this file are Project-level extensions and sit at the top level -- do not
    // copy their placement here.
    sourceSets.getByName("androidTest") {
        // srcDirs() appends; it does not replace src/androidTest/assets.
        assets.srcDirs("$projectDir/schemas")
    }

    testOptions {
        unitTests {
            // Robolectric needs the merged manifest + resources on the test classpath.
            isIncludeAndroidResources = true
            all {
                it.useJUnitPlatform()
            }
        }
    }
}

// AGP 9.0 archivesName — produces FastBeat-debug.apk / FastBeat-release.apk.
// `base` is a Project-level extension (from the base plugin), so it must live at
// the top level, not inside the android {} (ApplicationExtension) block.
base {
    archivesName = "FastBeat"
}

// KSP config (Room schema export). `ksp` is a Project-level extension from the
// KSP plugin, so — like `base` — it belongs at the top level, not inside android {}.
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// Static analysis. `buildUponDefaultConfig` keeps detekt's built-in rules and layers detekt.yml
// on top, so the config file only records our deviations rather than restating everything.
//
// A BASELINE is used deliberately: the point of adding detekt now, before the P4-E decomposition,
// is that pre-existing violations get recorded once and every *newly written* file is held to the
// full rule set. Baselining after the extraction would silently absolve the new code too.
// Regenerate with `./gradlew detektBaseline` only when you have consciously accepted new debt.
//
// Type resolution is NOT enabled: detekt 1.23.8 embeds a Kotlin 1.9 compiler and this project is on
// Kotlin 2.2.10, so `detektMain` (the type-resolving variant) is not reliable here. The syntax-only
// analysis still catches the majority of rules.
detekt {
    buildUponDefaultConfig = true
    parallel = true
    config.setFrom(files("$rootDir/detekt.yml"))
    baseline = file("$rootDir/detekt-baseline.xml")
    source.setFrom(files("src/main/java", "src/test/java", "src/androidTest/java"))
}

tasks.withType<io.gitlab.arturbosch.detekt.Detekt>().configureEach {
    jvmTarget = "11"
    reports {
        html.required.set(true)
        xml.required.set(true)
        sarif.required.set(false)
        md.required.set(false)
        txt.required.set(false)
    }
}
tasks.withType<io.gitlab.arturbosch.detekt.DetektCreateBaselineTask>().configureEach {
    jvmTarget = "11"
}

// Set Kotlin JVM target (replaces the deprecated android { kotlinOptions {} } DSL)
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11)
    }
}

// ---------------------------------------------------------------------------------------------
// Instrumentation classpath hygiene.
//
// mockk-android drags in JUnit 5 (Jupiter 5.8.2) transitively. Instrumentation tests execute under
// AndroidJUnitRunner, which is a JUnit *4* runner -- Jupiter cannot run there at all. Worse, its six
// jars each ship META-INF/LICENSE.md, and the resource merger refuses to collapse them, so
// :app:mergeDebugAndroidTestJavaResource fails and the whole androidTest source set is unbuildable.
//
// This excludes the unusable artifacts at the source rather than masking the symptom with a global
// packaging { resources { excludes } } block -- that would also alter the *shipped* APK's contents,
// which is a change to production output for a test-only problem.
//
// Scoped to androidTest only. The JVM unit-test classpath keeps JUnit 5, which Kotest requires via
// useJUnitPlatform().
// ---------------------------------------------------------------------------------------------
configurations.named("androidTestImplementation") {
    exclude(group = "org.junit.jupiter")
    exclude(group = "org.junit.platform")
}

// An unsigned release APK is a legitimate outcome (fork, or CI without secrets) but never a
// desirable one, so it is announced at the moment it happens rather than left to be discovered
// when `adb install` rejects the file. Captured as a Boolean, not the credential map, so nothing
// secret can reach a task action or a build scan.
val releaseIsSigned = releaseSigning != null

tasks.matching { it.name == "packageRelease" }.configureEach {
    doFirst {
        if (!releaseIsSigned) {
            logger.lifecycle(
                "\nFastBeat: no signing credentials found -- this release APK will be UNSIGNED " +
                    "and cannot be installed or uploaded.\n" +
                    "Provide keystore.properties in the repo root, or set FASTBEAT_KEYSTORE_FILE, " +
                    "FASTBEAT_KEYSTORE_PASSWORD, FASTBEAT_KEY_ALIAS and FASTBEAT_KEY_PASSWORD.\n" +
                    "See CONTRIBUTING.md > Building a release APK.\n",
            )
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
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)

    implementation(libs.google.material)
    implementation(libs.material.icons.extended)

    // Hilt Dependency Injection
    implementation(libs.hilt.navigation.compose)
    implementation(libs.hilt.android)
    implementation(libs.androidx.compose.animation.core)
    implementation(libs.androidx.compose.ui)
    ksp(libs.hilt.compiler)

    // Navigation for switching screens
    implementation(libs.navigation.compose)

    // Media3 (Modern ExoPlayer replacement)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.media3.ui)
    // Shrink-it export: trims and joins segments into one AAC/M4A file, on-device, no FFmpeg.
    implementation(libs.media3.transformer)

    // Coil for loading album art
    implementation(libs.coil.compose)
    implementation(libs.coil.gif) // animated GIF/WebP in the image grid and viewer

    // Lifecycle integration
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)

    // Parses the legacy playlists.json file — see PlaylistRepository.migrateLegacyData
    implementation(libs.kotlinx.serialization.json)

    // Baseline Profile (P5-E). `profileinstaller` is what actually applies the profile on devices
    // that do not receive it through Play; without it the profile ships but never takes effect.
    implementation(libs.androidx.profileinstaller)
    baselineProfile(project(":baselineprofile"))

    // Room Database
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    // Preferences DataStore, not Proto: the sort keys are generated at runtime
    // (audio_sort_$playlistId and friends), an unbounded key space Proto cannot model
    // without restructuring into an explicit map. See OQ-3.
    implementation(libs.androidx.datastore.preferences)
    ksp(libs.room.compiler)

    // Adaptive Layouts
    implementation(libs.window)
    implementation(libs.adaptive)
    implementation(libs.adaptive.layout)
    implementation(libs.adaptive.navigation)

    // ---------- Unit tests (src/test, JVM + Robolectric, JUnit Platform) ----------
    testImplementation(libs.kotest.runner.junit5) // Kotest on the JUnit 5 platform
    testImplementation(libs.kotest.assertions.core) // shouldBe / shouldContain matchers
    testImplementation(libs.kotest.property) // property-based testing
    testImplementation(libs.kotest.extensions.robolectric) // @RobolectricTest for Kotest specs
    testImplementation(libs.mockk) // idiomatic Kotlin mocking
    testImplementation(libs.turbine) // Flow/StateFlow assertions
    testImplementation(libs.kotlinx.coroutines.test) // runTest, TestDispatcher
    testImplementation(libs.robolectric) // Android framework on the JVM
    testImplementation(libs.androidx.arch.core.testing) // InstantTaskExecutorRule
    testImplementation(libs.androidx.test.core.ktx) // ApplicationProvider, etc.
    testImplementation(libs.room.testing) // in-memory Room + migration tests
    // Compose UI tests (P5-G) run here rather than in androidTest, on Robolectric, so they run in
    // CI without an emulator — the same trade-off OQ-8 settled for the DAO and repository tests.
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.ui.test.junit4) // createComposeRule, onNodeWithText, performClick
    testImplementation(libs.androidx.ui.test.manifest) // ComponentActivity for the test host
    // Robolectric is a JUnit *4* runner, and `kotest-extensions-robolectric` 0.5.0 is a
    // Kotest-4-era artifact (it targets kotest 4.6.3 / robolectric 4.6.1, its extension class
    // is `internal`, and 0.5.0 is the newest release that exists) -- so it cannot drive
    // Robolectric under Kotest 5.9.1. Specs needing an Android Context therefore run as JUnit 4
    // via the vintage engine, alongside the Kotest specs on the same JUnit Platform.
    testImplementation(libs.junit) // JUnit 4 API for Robolectric-driven specs
    testRuntimeOnly(libs.junit.vintage.engine) // runs those JUnit 4 specs on JUnit Platform

    // ---------- Instrumented tests (src/androidTest, on-device/emulator) ----------
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation(libs.mockk.android)
    androidTestImplementation(libs.turbine)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.hilt.android.testing) // HiltAndroidRule, @HiltAndroidTest
    // MigrationTestHelper is a JUnit4 TestRule that needs an Instrumentation context, so it has to
    // be here. The existing testImplementation(libs.room.testing) stays -- P4-A uses it for
    // in-memory DAO tests on the JVM. Both source sets legitimately need the artifact.
    androidTestImplementation(libs.room.testing) // MigrationTestHelper
    kspAndroidTest(libs.hilt.compiler)

    // ---------- Debug-only tooling for Compose tests ----------
    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
