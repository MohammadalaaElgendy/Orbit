import java.io.FileInputStream
import java.util.Base64
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("dev.flutter.flutter-gradle-plugin")
}

// Parse --dart-define values passed by Flutter (comma-separated Base64 KEY=VALUE entries)
val dartDefines = mutableMapOf<String, String>()
if (project.hasProperty("dart-defines")) {
    val rawDefines = project.property("dart-defines").toString()
    rawDefines.split(",").forEach { entry ->
        if (entry.isNotBlank()) {
            val decoded = String(Base64.getDecoder().decode(entry), Charsets.UTF_8)
            val parts = decoded.split("=", limit = 2)
            if (parts.size == 2) {
                dartDefines[parts[0]] = parts[1]
            }
        }
    }
}

val appEnv = (dartDefines["APP_ENV"] ?: "release").lowercase()
val isDevEnv = appEnv == "dev"

// Strict signing isolation: Dev builds NEVER read key.properties; Release builds NEVER read dev_key.properties
fun loadSigningProperties(fileName: String): Properties? {
    val propFile = rootProject.file(fileName)
    if (!propFile.exists()) return null
    val props = Properties()
    FileInputStream(propFile).use { props.load(it) }
    val requiredKeys = listOf("storeFile", "storePassword", "keyAlias", "keyPassword")
    return if (requiredKeys.all { !props.getProperty(it).isNullOrBlank() }) props else null
}

val releaseKeystoreProperties = if (!isDevEnv) loadSigningProperties("key.properties") else null
val devKeystoreProperties = if (isDevEnv) loadSigningProperties("dev_key.properties") else null

// Determine whether to enable ABI splits automatically
val requestedTasks = gradle.startParameter.taskNames.map { it.lowercase() }
val isBundleTask = requestedTasks.any { it.contains("bundle") }
val isReleaseApkTask = requestedTasks.any { it.contains("assemblerelease") }
val cliSplitPerAbi = project.findProperty("split-per-abi")?.toString()?.toBoolean() ?: false
val hasTargetPlatform = project.hasProperty("target-platform")
val autoSplitApk = isReleaseApkTask && !isBundleTask && !cliSplitPerAbi && !hasTargetPlatform
val enableAbiSplits = !isBundleTask && (cliSplitPerAbi || autoSplitApk)

val appDisplayName = if (isDevEnv) "Orbit Dev" else "Orbit"
val baseVersionName = flutter.versionName
val baseVersionCode = flutter.versionCode

android {
    namespace = "com.mohammad.alaa.orbit"

    compileSdk = 36
    ndkVersion = "28.2.13676358"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    defaultConfig {
        applicationId = if (isDevEnv) "com.mohammad.alaa.orbit.dev" else "com.mohammad.alaa.orbit"
        minSdk = flutter.minSdkVersion
        targetSdk = 36

        versionCode = baseVersionCode
        versionName = if (isDevEnv) "$baseVersionName-dev" else baseVersionName

        manifestPlaceholders["appName"] = appDisplayName
    }

    signingConfigs {
        if (releaseKeystoreProperties != null) {
            create("release") {
                keyAlias = releaseKeystoreProperties.getProperty("keyAlias")
                keyPassword = releaseKeystoreProperties.getProperty("keyPassword")
                storeFile = file(releaseKeystoreProperties.getProperty("storeFile"))
                storePassword = releaseKeystoreProperties.getProperty("storePassword")
            }
        }
        if (devKeystoreProperties != null) {
            create("devRelease") {
                keyAlias = devKeystoreProperties.getProperty("keyAlias")
                keyPassword = devKeystoreProperties.getProperty("keyPassword")
                storeFile = file(devKeystoreProperties.getProperty("storeFile"))
                storePassword = devKeystoreProperties.getProperty("storePassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true

            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )

            signingConfig = if (isDevEnv) {
                signingConfigs.findByName("devRelease") ?: signingConfigs.getByName("debug")
            } else {
                signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
            }
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

flutter {
    source = "../.."
}

// Configure ABI splits AFTER flutter { source = "../.." } to override Flutter Gradle Plugin defaults
if (enableAbiSplits) {
    val abiVersionCodes = mapOf(
        "armeabi-v7a" to 1,
        "arm64-v8a" to 2,
        "x86_64" to 4,
    )

    android {
        defaultConfig {
            ndk {
                abiFilters.clear()
            }
        }
        splits {
            abi {
                isEnable = true
                reset()
                include("armeabi-v7a", "arm64-v8a", "x86_64")
                isUniversalApk = false
            }
        }
        applicationVariants.all {
            outputs.all {
                val apkOutput = this as com.android.build.gradle.api.ApkVariantOutput
                val abiFilter = apkOutput.getFilter(com.android.build.VariantOutput.FilterType.ABI)
                val abiMultiplier = abiVersionCodes[abiFilter]
                if (abiMultiplier != null) {
                    apkOutput.versionCodeOverride = abiMultiplier * 1000 + baseVersionCode
                }
            }
        }
    }
}

// Copy split APKs into dedicated release/ or dev/ folders and maintain app-release.apk for auto-split CLI compatibility
tasks.matching { it.name == "assembleRelease" }.configureEach {
    doLast {
        val flutterApkDir = layout.buildDirectory.dir("outputs/flutter-apk").get().asFile
        val gradleApkDir = layout.buildDirectory.dir("outputs/apk/release").get().asFile
        val targetSubDir = File(flutterApkDir, if (isDevEnv) "dev" else "release")
        targetSubDir.mkdirs()

        val abis = listOf("armeabi-v7a", "arm64-v8a", "x86_64")
        for (abi in abis) {
            val sourceApk = listOf(
                File(flutterApkDir, "app-$abi-release.apk"),
                File(gradleApkDir, "app-$abi-release.apk"),
            ).firstOrNull { it.exists() }

            if (sourceApk != null) {
                val destName = if (isDevEnv) {
                    "Orbit Dev $baseVersionName-dev-$abi.apk"
                } else {
                    "Orbit $baseVersionName-$abi.apk"
                }
                sourceApk.copyTo(File(targetSubDir, destName), overwrite = true)

                // Ensure Flutter CLI finds app-release.apk when auto-split runs without --split-per-abi
                if (autoSplitApk && abi == "arm64-v8a") {
                    flutterApkDir.mkdirs()
                    sourceApk.copyTo(File(flutterApkDir, "app-release.apk"), overwrite = true)
                }
            }
        }
    }
}

dependencies {
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
}
