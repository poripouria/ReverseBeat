// ─────────────────────────────────────────────────────────────────────────────
// app/build.gradle.kts
// ─────────────────────────────────────────────────────────────────────────────

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

val appVersionName = "3.0.0"

android {
    namespace = "com.reversebeat"
    compileSdk = 35

    sourceSets {
        getByName("main") {
            manifest.srcFile("AndroidManifest.xml")
            java.srcDirs("app", "ui", "data", "domain", "di")
            res.srcDirs("res")
        }
    }

    defaultConfig {
        applicationId = "com.reversebeat"
        minSdk = 26
        targetSdk = 35
        versionCode = 30
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        debug {
            isMinifyEnabled = false
            // غیرفعال کردن تست اتمی برای جلوگیری از تولید Split APK که روی گوشی نصب نمی‌شود
            vcsInfo.include = false
        }
        release {
            isMinifyEnabled = false
            // For local sideload testing only; production releases need a dedicated key.
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
        freeCompilerArgs += listOf(
            "-opt-in=androidx.compose.material3.ExperimentalMaterial3Api",
            "-opt-in=androidx.compose.animation.ExperimentalAnimationApi",
            "-opt-in=androidx.compose.foundation.layout.ExperimentalLayoutApi",
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    applicationVariants.all {
        val variant = this
        variant.outputs.all {
            val output = this as com.android.build.gradle.internal.api.ApkVariantOutputImpl
            val fileName = "ReverseBeat${variant.versionName}-${variant.name}.apk"
            output.outputFileName = fileName
        }
    }
}

// کپی هوشمند آخرین APK کامل ساخته شده به روت پروژه
tasks.matching { it.name == "assembleDebug" }.configureEach {
    doLast {
        val buildType = "debug"
        val versionName = appVersionName
        
        // فقط در پوشه نهایی outputs دنبال فایل بگردیم تا مطمئن شویم نسخه کامل است
        val apkDir = file("build/outputs/apk/$buildType")
        
        // پیدا کردن فایل APK اصلی (که حجم بیشتری دارد و نسخه کامل است)
        val apkFile = apkDir.listFiles()?.find { it.name.endsWith(".apk") }
        
        if (apkFile != null && apkFile.exists()) {
            val destination =
                layout.projectDirectory.dir("../").file("ReverseBeat$versionName-debug.apk")
            apkFile.copyTo(destination.asFile, overwrite = true)
            println("Final APK found and copied: ${apkFile.absolutePath}")
        } else {
            // اگر در outputs نبود، احتمالاً بیلد ناقص بوده یا فقط برای شبیه‌ساز بوده
            println("Warning: Final APK not found in outputs. Please run 'Rebuild Project'.")
        }
    }
}

tasks.matching { it.name == "assembleRelease" }.configureEach {
    doLast {
        val buildType = "release"
        val versionName = appVersionName
        val apkDir = file("build/outputs/apk/$buildType")
        val apkFile = apkDir.listFiles()?.find { it.name.endsWith(".apk") }
        if (apkFile != null && apkFile.exists()) {
            val releaseDir = layout.projectDirectory.dir("../release").asFile
            if (!releaseDir.exists()) releaseDir.mkdirs()
            val destination = file("${releaseDir.absolutePath}/ReverseBeat-v$versionName-release.apk")
            apkFile.copyTo(destination, overwrite = true)
            println("Release APK successfully copied to: ${destination.absolutePath}")
        } else {
            println("Warning: Release APK not found in outputs.")
        }
    }
}

dependencies {
    // ── Jetpack Compose ───────────────────────────────────────────────────────
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.material3)
    implementation(libs.compose.animation)
    implementation(libs.compose.foundation)
    implementation(libs.compose.runtime)
    implementation(libs.activity.compose)

    // ── Navigation ────────────────────────────────────────────────────────────
    implementation(libs.navigation.compose)

    // ── Hilt DI ───────────────────────────────────────────────────────────────
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)
    implementation(libs.hilt.navigation.compose)

    // ── Networking ────────────────────────────────────────────────────────────
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)

    // ── Media3 / ExoPlayer ────────────────────────────────────────────────────
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)

    // ── Lifecycle ─────────────────────────────────────────────────────────────
    implementation(libs.lifecycle.viewmodel.compose)
    implementation(libs.lifecycle.runtime.compose)

    // ── Coroutines ────────────────────────────────────────────────────────────
    implementation(libs.kotlinx.coroutines.android)

    // ── Testing ───────────────────────────────────────────────────────────────
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
}

