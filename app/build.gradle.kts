import java.util.Properties
import com.android.build.api.variant.ApplicationAndroidComponentsExtension

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val versionPropsFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
    if (versionPropsFile.exists()) versionPropsFile.inputStream().use { load(it) }
}

fun bumpVersion(current: String): String {
    val parts = current.trim().split(".")
    val major = parts.getOrNull(0)?.toIntOrNull() ?: 1
    val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
    val patch = parts.getOrNull(2)?.toIntOrNull() ?: 0
    // Auto-bump by +0.0.5 (e.g. 1.11.0 -> 1.11.5 -> 1.12.0)
    val nextPatch = patch + 5
    return if (nextPatch >= 10) "${major}.${minor + 1}.0" else "${major}.${minor}.${nextPatch}"
}

val autoBumpVersion = gradle.startParameter.taskNames.any { task ->
    val t = task.lowercase()
    t.contains("assemble") || t.contains("bundle")
}
val currentVersionName = versionProps.getProperty("versionName", "1.11.0")
val currentVersionCode = versionProps.getProperty("versionCode", "42").toIntOrNull() ?: 42
val resolvedVersionName = if (autoBumpVersion) bumpVersion(currentVersionName) else currentVersionName
val resolvedVersionCode = if (autoBumpVersion) currentVersionCode + 1 else currentVersionCode
if (autoBumpVersion) {
    versionProps["versionName"] = resolvedVersionName
    versionProps["versionCode"] = resolvedVersionCode.toString()
    versionPropsFile.outputStream().use { versionProps.store(it, "Billas Radio auto-bumped version") }
}

android {
    namespace = "com.billasradio.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.billasradio.app"
        minSdk = 29
        //noinspection OldTargetApi
        targetSdk = 36
        versionCode = resolvedVersionCode
        versionName = resolvedVersionName

        buildConfigField("Long", "BUILD_TIME", "${System.currentTimeMillis()}L")
    }

    signingConfigs {
        create("release") {
            val storeFileProp = providers.gradleProperty("BILLAS_RADIO_STORE_FILE")
            if (storeFileProp.isPresent) {
                storeFile = file(storeFileProp.get())
                storePassword = providers.gradleProperty("BILLAS_RADIO_STORE_PASSWORD").orNull
                keyAlias = providers.gradleProperty("BILLAS_RADIO_KEY_ALIAS").orNull
                keyPassword = providers.gradleProperty("BILLAS_RADIO_KEY_PASSWORD").orNull
            }
        }
        create("debugConfig") {
            storeFile = file("${rootDir}/debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            applicationIdSuffix = ".debug"
            signingConfig = signingConfigs.getByName("debugConfig")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    bundle {
        language {
            // The app has an in-app language switcher; locale splits would hide languages.
            enableSplit = false
        }
    }

    useLibrary("android.car", false)
}

// Name APKs like billasradio.v1.13.5.apk, and keep app-debug.apk in sync for emulator installs.
androidComponents {
    onVariants { variant ->
        variant.outputs.forEach { output ->
            output.outputFileName.set("billasradio.v$resolvedVersionName.apk")
        }
    }
}

tasks.configureEach {
    if (name == "assembleDebug") {
        val apkDirProvider = layout.buildDirectory.dir("outputs/apk/debug")
        val rootDirFile = rootProject.projectDir
        val rootBuildDir = rootProject.projectDir.resolve("build")
        val dotBuildDir = rootProject.projectDir.resolve(".build")
        val rootApkDir = rootProject.projectDir.resolve("apk")
        val apkFileName = "billasradio.v$resolvedVersionName.apk"
        doLast {
            val apkDir = apkDirProvider.get().asFile
            val namedApk = apkDir.resolve(apkFileName)
            val defaultApk = apkDir.resolve("app-debug.apk")
            if (namedApk.exists()) {
                namedApk.copyTo(defaultApk, overwrite = true)
                listOf(rootDirFile, rootBuildDir, dotBuildDir).forEach { dir ->
                    dir.listFiles { file ->
                        file.isFile && file.name.startsWith("billasradio.v") && file.name.endsWith(".apk")
                    }?.forEach { it.delete() }
                }
                if (dotBuildDir.exists() && dotBuildDir.listFiles()?.isEmpty() == true) {
                    dotBuildDir.delete()
                }
                rootApkDir.mkdirs()
                rootApkDir.listFiles { file ->
                    file.isFile && file.name.startsWith("billasradio.v") && file.name.endsWith(".apk")
                }?.forEach { it.delete() }
                namedApk.copyTo(rootApkDir.resolve(apkFileName), overwrite = true)
            }
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.tv.foundation)
    implementation(libs.androidx.tv.material)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.retrofit)
    implementation(libs.retrofit.gson)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.hls)
    implementation(libs.media3.dash)
    implementation(libs.media3.session)
    implementation(libs.media3.ui)
    implementation(libs.coil.compose)
    implementation(libs.kotlinx.coroutines.guava)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
