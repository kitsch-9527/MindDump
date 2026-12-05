import java.io.File
import java.util.Properties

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

    // Release 签名：凭据在根目录 keystore/keystore.properties（已 gitignore，不入库）。
    // 凭据缺失时回退 debug 签名，保证无 keystore 环境仍能出 release 包。
    val keystoreProps = Properties().apply {
        val f = rootProject.file("keystore/keystore.properties")
        if (f.isFile) f.inputStream().use { load(it) }
    }
    val hasReleaseSigning = keystoreProps.size > 0
    signingConfigs {
        create("release") {
            if (hasReleaseSigning) {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
        }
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

// release 专属 lintVital 任务同样读取 src/main/assets/web（前端产物目录），需显式声明依赖。
tasks.matching { it.name.lowercase().contains("lintvital") }.configureEach {
    dependsOn(buildWebFrontend)
}

/**
 * 模拟器测试 APK：完整 debug 包含 163MB 语音模型 + 四套 ABI，低磁盘 AVD 无法安装。
 * 该任务在完整包基础上剥离语音模型与非 arm64 ABI，并用 debug keystore 重签，
 * 输出 build/outputs/apk/emulator/app-emulator-debug.apk。
 *
 * 用法：./gradlew :app:emulatorTestApk
 * 注意：包内无语音模型，语音/模型安装相关用例不可用；组件调试页仍可用。
 */
val emulatorTestApk by tasks.registering {
    group = "verification"
    description = "Build a slim arm64 debug APK for low-storage Android emulators"
    dependsOn("assembleDebug")
    val sdkDir = android.sdkDirectory
    val fullApk = layout.buildDirectory.file("outputs/apk/debug/app-debug.apk")
    val outDir = layout.buildDirectory.dir("outputs/apk/emulator")
    inputs.file(fullApk)
    outputs.file(outDir.map { it.file("app-emulator-debug.apk") })
    doLast {
        fun run(vararg command: String) {
            val process = ProcessBuilder(*command).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val code = process.waitFor()
            check(code == 0) { "Command failed ($code): ${command.joinToString(" ")}\n$output" }
        }

        val apk = fullApk.get().asFile
        require(apk.isFile) { "debug APK missing: ${apk.absolutePath}" }
        val out = outDir.get().asFile.apply { mkdirs() }
        val unsigned = File(out, "app-emulator-unsigned.apk")
        val aligned = File(out, "app-emulator-aligned.apk")
        val signed = File(out, "app-emulator-debug.apk")
        unsigned.delete()
        aligned.delete()
        signed.delete()
        apk.copyTo(unsigned, overwrite = true)

        // 去掉语音模型与非 arm64 ABI（AVD 为 arm64；低磁盘模拟器只装得下瘦身包）
        run(
            "zip", "-d", unsigned.absolutePath,
            "assets/models/*",
            "lib/x86/*",
            "lib/x86_64/*",
            "lib/armeabi-v7a/*",
        )

        val buildTools = sdkDir.resolve("build-tools")
            .listFiles()
            ?.filter { it.isDirectory }
            ?.maxByOrNull { it.name }
            ?: error("Android build-tools not found under $sdkDir")
        run(
            File(buildTools, "zipalign").absolutePath,
            "-f", "4", unsigned.absolutePath, aligned.absolutePath,
        )

        val keystore = File(System.getProperty("user.home"), ".android/debug.keystore")
        require(keystore.isFile) { "debug keystore not found: ${keystore.absolutePath}" }
        run(
            File(buildTools, "apksigner").absolutePath,
            "sign",
            "--ks", keystore.absolutePath,
            "--ks-pass", "pass:android",
            "--key-pass", "pass:android",
            "--ks-key-alias", "androiddebugkey",
            "--out", signed.absolutePath,
            aligned.absolutePath,
        )

        unsigned.delete()
        aligned.delete()
        logger.lifecycle(
            "Emulator test APK: ${signed.absolutePath} (${signed.length() / 1024 / 1024} MB)",
        )
    }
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
