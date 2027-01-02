plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

val gameVersion = "0.1.0"

android {
    namespace = "game.perpetual.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "game.perpetual.app"
        minSdk = 29
        targetSdk = 36
        versionName = gameVersion
        // major x 10000 + minor x 100 + patch (spec 9.1)
        versionCode = gameVersion.split(".").map(String::toInt).let { (major, minor, patch) -> major * 10_000 + minor * 100 + patch }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        // DEV_TOOLS: the debug file and the speed test. A constant, so that R8 takes them out of the release
        debug {
            buildConfigField("boolean", "DEV_TOOLS", "true")
            // The made-up languages of the translation check (10.13)
            isPseudoLocalesEnabled = true
        }
        release {
            buildConfigField("boolean", "DEV_TOOLS", "false")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // As the release, but installable: signed with the debug key that the Android plugin makes on each computer.
        // Used for speed tests on a phone and by :benchmark
        create("speed") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            isProfileable = true
            buildConfigField("boolean", "DEV_TOOLS", "true")
            // Names stay readable, so that a crash in a debug file can be read without the mapping of that build
            proguardFiles("speed-rules.pro")
            matchingFallbacks += "release"
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    testOptions {
        // Each test gets a new process and the app's files stay, so a pair of tests can check what survives a
        // killed process (T-UI-1). See ProcessDeathTest. Do not set clearPackageData.
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
        unitTests {
            isReturnDefaultValues = true // android.util.Log and the like do nothing instead of throwing
            all { it.useJUnitPlatform() }
        }
    }

    sourceSets {
        // The art. Read a file with context.assets.open("atlas.png")
        named("main") { assets.directories += layout.settingsDirectory.dir("assets/sprites").asFile.path }
        // Fakes used by both the unit tests and the tests on a phone
        named("test") { kotlin.directories += "src/sharedTest/java" }
        named("androidTest") { kotlin.directories += "src/sharedTest/java" }
    }

    // The usual pattern, then what assets/sprites holds for people: its README and the source files of the art
    androidResources {
        ignoreAssetsPattern = "!.svn:!.git:!.ds_store:!*.scc:.*:<dir>_*:!CVS:!thumbs.db:!picasa.ini:!*~:!*.md:!<dir>source"
    }

    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

kotlin { jvmToolchain(17) }

dependencies {
    implementation(project(":core"))
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    debugImplementation(libs.compose.ui.tooling)
    debugImplementation(libs.compose.ui.test.manifest)

    // On the computer: JUnit 6
    testImplementation(testFixtures(project(":core")))
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlinx.coroutines.test)
    testRuntimeOnly(libs.junit.platform.launcher)

    // On a phone or emulator: JUnit 4, which AndroidX Test needs
    androidTestImplementation(testFixtures(project(":core")))
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.androidx.test.runner)
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.test.uiautomator)
    androidTestUtil(libs.androidx.test.orchestrator)
}
