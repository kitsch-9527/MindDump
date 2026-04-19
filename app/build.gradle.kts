import java.io.File
import java.net.URI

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

tasks.register("downloadSherpaOnnxAar") {
    outputs.file(sherpaOnnxAarFile)
    doLast {
        sherpaOnnxAarFile.parentFile?.mkdirs()
        if (!sherpaOnnxAarFile.exists()) {
            URI(sherpaOnnxAarUrl).toURL().openStream().use { input ->
                sherpaOnnxAarFile.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }
}

tasks.register("downloadSherpaAsrModel") {
    outputs.file(sherpaAsrModelAssetFile)
    doLast {
        sherpaAsrModelAssetFile.parentFile?.mkdirs()
        if (!sherpaAsrModelAssetFile.exists()) {
            URI(sherpaAsrModelArchiveUrl).toURL().openStream().use { input ->
                sherpaAsrModelAssetFile.outputStream().use { output -> input.copyTo(output) }
            }
        }
    }
}

tasks.named("preBuild").configure {
    dependsOn("downloadSherpaOnnxAar", "downloadSherpaAsrModel")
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