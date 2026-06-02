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
        versionCode = 11
        versionName = "1.1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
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

// کپی هوشمند آخرین APK ساخته شده به روت پروژه
tasks.matching { it.name == "assembleDebug" }.configureEach {
    doLast {
        val buildType = "debug"
        val versionName = "1.1.0"
        
        // مسیرهای احتمالی که اندروید استودیو APK را در آن‌ها می‌سازد
        val searchPaths = listOf(
            "build/outputs/apk/$buildType",
            "build/intermediates/apk/$buildType"
        )
        
        // پیدا کردن جدیدترین فایل APK در تمام مسیرها
        val latestApk = searchPaths
            .map { file(it) }
            .filter { it.exists() }
            .flatMap { it.walkTopDown().filter { f -> f.name.endsWith(".apk") }.toList() }
            .maxByOrNull { it.lastModified() }
        
        if (latestApk != null && latestApk.exists()) {
            val destination = layout.projectDirectory.dir("../").file("ReverseBeat$versionName.apk")
            latestApk.copyTo(destination.asFile, overwrite = true)
            println("Latest APK found: ${latestApk.absolutePath}")
            println("Successfully copied to root as: ${destination.asFile.name}")
        } else {
            println("Warning: No APK file found to copy.")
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
    androidTestImplementation(libs.compose.ui.test.junit4)
}

