import java.io.File
import java.net.URI
import org.gradle.api.GradleException

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

private val sherpaOnnxAarVersion = "1.12.36"
private val sherpaOnnxAarUrl =
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/v${sherpaOnnxAarVersion}/sherpa-onnx-${sherpaOnnxAarVersion}.aar"
/** Matches [app/libs/sherpa-onnx-maven/.../sherpa-onnx-aar-1.12.36.pom] (committed). */
private val sherpaOnnxAarFile: File =
    layout.projectDirectory
        .dir("libs/sherpa-onnx-maven/minddump/local/sherpa-onnx-aar/$sherpaOnnxAarVersion")
        .file("sherpa-onnx-aar-$sherpaOnnxAarVersion.aar")
        .asFile

/** Bundled into APK as `assets/models/...` (see SherpaOnnxModelInstaller). */
private val sherpaAsrModelArchiveName =
    "sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2"
private val sherpaAsrModelArchiveUrl =
    "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/$sherpaAsrModelArchiveName"
private val sherpaAsrModelAssetFile: File =
    layout.projectDirectory.dir("src/main/assets/models").asFile.resolve(sherpaAsrModelArchiveName)

/**
 * Must run during configuration (not in an execution-only task): resolving
 * `implementation("minddump.local:sherpa-onnx-aar:…")` happens before `preBuild`.
 */
private fun ensureSherpaOnnxAarPresent() {
    if (sherpaOnnxAarFile.exists()) return
    sherpaOnnxAarFile.parentFile?.mkdirs()
    if (gradle.startParameter.isOffline) {
        throw GradleException(
            "Missing Sherpa ONNX AAR at ${sherpaOnnxAarFile.absolutePath}. " +
                "Run a networked build once (without --offline), or copy the file from:\n" +
                sherpaOnnxAarUrl
        )
    }
    logger.lifecycle("Downloading Sherpa ONNX AAR to ${sherpaOnnxAarFile.absolutePath} …")
    URI(sherpaOnnxAarUrl).toURL().openStream().use { input ->
        sherpaOnnxAarFile.outputStream().use { output -> input.copyTo(output) }
    }
}

ensureSherpaOnnxAarPresent()

android {
    namespace = "com.example.minddump"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        applicationId = "com.example.minddump"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    // Large Sherpa model must stay STORED in APK so [AssetManager.openFd] works (length + mmap).
    androidResources {
        noCompress += "bz2"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
    }
}

// Task bodies must not call script-local functions or close over script properties
// (breaks configuration cache); paths are duplicated intentionally.
// Do not use `gradle.startParameter` in doLast — it binds to the script and breaks the CC.
tasks.register("downloadSherpaOnnxAar") {
    val rel =
        "libs/sherpa-onnx-maven/minddump/local/sherpa-onnx-aar/$sherpaOnnxAarVersion/sherpa-onnx-aar-$sherpaOnnxAarVersion.aar"
    val downloadUrl = sherpaOnnxAarUrl
    val target = layout.projectDirectory.file(rel).asFile
    outputs.file(target)
    doLast {
        target.parentFile?.mkdirs()
        if (target.exists()) return@doLast
        logger.lifecycle("Downloading Sherpa ONNX AAR to ${target.absolutePath} …")
        URI(downloadUrl).toURL().openStream().use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
    }
}

tasks.register("downloadSherpaAsrModel") {
    val rel = "src/main/assets/models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2"
    val url =
        "https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-sense-voice-zh-en-ja-ko-yue-int8-2024-07-17.tar.bz2"
    val target = layout.projectDirectory.file(rel).asFile
    outputs.file(target)
    doLast {
        target.parentFile?.mkdirs()
        if (target.exists()) return@doLast
        logger.lifecycle("Downloading Sherpa ASR model to ${target.absolutePath} …")
        URI(url).toURL().openStream().use { input ->
            target.outputStream().use { output -> input.copyTo(output) }
        }
    }
}

tasks.named("preBuild").configure {
    // AAR is fetched during configuration (see [ensureSherpaOnnxAarPresent]); only the model stays here.
    dependsOn("downloadSherpaAsrModel")
}

dependencies {
    implementation("minddump.local:sherpa-onnx-aar:$sherpaOnnxAarVersion")
    implementation("org.apache.commons:commons-compress:1.27.1")
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation("androidx.compose.material:material-icons-extended")
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.coil)
    implementation(libs.coil.compose)
    implementation(libs.markwon.core)
    implementation(libs.markwon.editor)
    implementation(libs.markwon.image)
    implementation(libs.markwon.image.coil)
    implementation(libs.markwon.strikethrough)
    implementation(libs.markwon.tasklist)
    implementation(libs.jetbrains.markdown)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.tooling)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}