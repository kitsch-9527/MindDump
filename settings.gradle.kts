pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven { url = uri("file://${settingsDir}/libs/sherpa-onnx-maven") }
    }
}
rootProject.name = "MindDump"
include(":core")
include(":service")
include(":app")
