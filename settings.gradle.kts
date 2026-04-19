pluginManagement {
    repositories {
        // Broad `com.google.*` on `google()` breaks KSP: that group must resolve from Maven Central.
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Prebuilt sherpa-onnx AAR is vendored as a file Maven repo so AGP can extract it
        // (implementation(files("*.aar")) often yields extractedFolder=null on AGP 9).
        maven {
            name = "SherpaOnnxPrebuilt"
            url = rootDir.resolve("app/libs/sherpa-onnx-maven").toURI()
            content {
                includeGroup("minddump.local")
            }
            metadataSources {
                mavenPom()
                artifact()
            }
        }
    }
}

rootProject.name = "MindDump"
include(":app")
