plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.minddump.app"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.minddump.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
    }
    kotlin {
        jvmToolchain(17)
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
        animationsDisabled = true
        execution = "ANDROIDX_TEST_ORCHESTRATOR"
    }
    aaptOptions {
        noCompress += "bz2"
    }
}

val webDir = file("src/web")

val buildWebFrontend by tasks.registering(Exec::class) {
    description = "Build Svelte frontend with Vite"
    workingDir = webDir
    commandLine("/opt/homebrew/bin/npm", "run", "build")
    // SPA 改动检测：Exec 任务不声明 inputs 时会被 UP-TO-DATE 跳过（实测教训）。
    inputs.dir("src/web/src")
    inputs.file("src/web/package.json")
    inputs.file("src/web/vite.config.ts")
    inputs.file("src/web/index.html")
    inputs.file("src/web/package-lock.json")
    inputs.file("src/web/svelte.config.js")
    inputs.file("src/web/tsconfig.json")
    outputs.dir("src/main/assets/web")
}

tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach {
    dependsOn(buildWebFrontend)
}

dependencies {
    implementation(project(":core"))
    implementation(project(":service"))
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.hilt.android)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.androidx.webkit)
    implementation(libs.androidx.window)
    implementation(libs.haze)
    implementation(libs.kotlinx.coroutines.android)
    testImplementation(libs.junit)
    testImplementation("io.mockk:mockk:1.13.12")
    testImplementation("org.json:json:20231013")
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.espresso)
    androidTestImplementation(libs.androidx.test.espresso.web)
    androidTestImplementation(libs.androidx.test.rules)
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    androidTestImplementation(libs.okhttp)
    androidTestUtil("androidx.test:orchestrator:1.4.2")
}
