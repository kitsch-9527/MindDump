import java.io.File
import java.net.URI

private val sherpaOnnxAarVersion = "1.12.36"
private val sherpaOnnxAarUrl = "https://github.com/k2-fsa/sherpa-onnx/releases/download/v${sherpaOnnxAarVersion}/sherpa-onnx-${sherpaOnnxAarVersion}.aar"
private val sherpaOnnxAarFile: File = rootProject.layout.projectDirectory
    .dir("libs/sherpa-onnx-maven/minddump/local/sherpa-onnx-aar/$sherpaOnnxAarVersion")
    .file("sherpa-onnx-aar-$sherpaOnnxAarVersion.aar").asFile

private fun ensureSherpaOnnxAarPresent() {
    if (sherpaOnnxAarFile.exists()) return
    val parentDir = sherpaOnnxAarFile.parentFile
    parentDir?.mkdirs()
    logger.lifecycle("Downloading Sherpa ONNX AAR to ${sherpaOnnxAarFile.absolutePath} ...")
    URI(sherpaOnnxAarUrl).toURL().openStream().use { input ->
        sherpaOnnxAarFile.outputStream().use { output -> input.copyTo(output) }
    }
    val pomFile = File(parentDir, sherpaOnnxAarFile.name.replace(".aar", ".pom"))
    if (!pomFile.exists()) {
        pomFile.writeText("""<?xml version="1.0" encoding="UTF-8"?>
<project>
  <groupId>minddump.local</groupId>
  <artifactId>sherpa-onnx-aar</artifactId>
  <version>$sherpaOnnxAarVersion</version>
  <packaging>aar</packaging>
</project>
""")
    }
}

ensureSherpaOnnxAarPresent()

plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.minddump.core"
    compileSdk = 36
    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    kotlin {
        jvmToolchain(17)
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.hilt.android)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation("minddump.local:sherpa-onnx-aar:1.12.36")
    implementation("org.apache.commons:commons-compress:1.27.1")
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation("org.json:json:20231013")
    // DB v24 迁移/schema 单测（α0）：Room MigrationTestHelper + 导出的 schema JSON
    testImplementation("androidx.room:room-testing:2.6.1")
}
