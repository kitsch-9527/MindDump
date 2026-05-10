# MindDump Rewrite Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Rewrite MindDump from scratch at `/Users/kitsch/code/anzhuo/MindDump` with multi-module architecture (core/service/app), WebView SPA (Svelte) for all UI except overlay/sidebar, preserve FNS sync + voice + trigger features, managed by jj.

**Architecture:** Three Gradle modules: `:core` (Room + repos + sync + voice + settings), `:service` (A11yService + overlays + notifications, native only), `:app` (WebView SPA + JSBridge + share). Hilt for DI. All UI except overlay/sidebar is Svelte SPA in WebView.

**Tech Stack:** Kotlin, Room, Hilt, Svelte + Vite, OkHttp, Sherpa-ONNX, jj (Jujutsu)

---

### Task 1: Project Scaffold

**Files:**
- Create: `settings.gradle.kts`
- Create: `build.gradle.kts`
- Create: `gradle.properties`
- Create: `gradle/libs.versions.toml`
- Create: `local.properties`
- Create: `.gitignore`
- Create: `core/build.gradle.kts`
- Create: `service/build.gradle.kts`
- Create: `app/build.gradle.kts`

- [ ] **Step 1: Initialize jj repo**

Run:
```bash
mkdir -p /Users/kitsch/code/anzhuo/MindDump
cd /Users/kitsch/code/anzhuo/MindDump
jj init --git
```

- [ ] **Step 2: Create Gradle version catalog**

`gradle/libs.versions.toml`:
```toml
[versions]
agp = "8.8.2"
kotlin = "2.1.10"
hilt = "2.53.1"
hilt-navigation-compose = "1.2.0"
room = "2.6.1"
ksp = "2.1.0-1.0.29"
compose-bom = "2025.02.00"
activity-compose = "1.10.0"
lifecycle = "2.9.0"
navigation-compose = "2.8.7"
datastore = "1.1.3"
coroutines = "1.9.0"
okhttp = "4.12.0"
# No sherpa-onnx version in catalog — downloaded as AAR at build time
markwon = "4.6.2"
coil = "2.7.0"

[libraries]
androidx-core-ktx = { group = "androidx.core", name = "core-ktx", version = "1.15.0" }
androidx-lifecycle-runtime-ktx = { group = "androidx.lifecycle", name = "lifecycle-runtime-ktx", version.ref = "lifecycle" }
androidx-lifecycle-viewmodel-compose = { group = "androidx.lifecycle", name = "lifecycle-viewmodel-compose", version.ref = "lifecycle" }
androidx-activity-compose = { group = "androidx.activity", name = "activity-compose", version.ref = "activity-compose" }
androidx-navigation-compose = { group = "androidx.navigation", name = "navigation-compose", version.ref = "navigation-compose" }
androidx-compose-bom = { group = "androidx.compose", name = "compose-bom", version.ref = "compose-bom" }
androidx-compose-ui = { group = "androidx.compose.ui", name = "ui" }
androidx-compose-ui-graphics = { group = "androidx.compose.ui", name = "ui-graphics" }
androidx-compose-ui-tooling-preview = { group = "androidx.compose.ui", name = "ui-tooling-preview" }
androidx-compose-ui-tooling = { group = "androidx.compose.ui", name = "ui-tooling" }
androidx-compose-material3 = { group = "androidx.compose.material3", name = "material3" }
androidx-compose-material-icons-extended = { group = "androidx.compose.material", name = "material-icons-extended" }
androidx-room-runtime = { group = "androidx.room", name = "room-runtime", version.ref = "room" }
androidx-room-ktx = { group = "androidx.room", name = "room-ktx", version.ref = "room" }
androidx-room-compiler = { group = "androidx.room", name = "room-compiler", version.ref = "room" }
androidx-datastore-preferences = { group = "androidx.datastore", name = "datastore-preferences", version.ref = "datastore" }
androidx-hilt-android = { group = "com.google.dagger", name = "hilt-android", version.ref = "hilt" }
androidx-hilt-compiler = { group = "com.google.dagger", name = "hilt-android-compiler", version.ref = "hilt" }
androidx-hilt-navigation-compose = { group = "androidx.hilt", name = "hilt-navigation-compose", version.ref = "hilt-navigation-compose" }
okhttp = { group = "com.squareup.okhttp3", name = "okhttp", version.ref = "okhttp" }
kotlinx-coroutines-android = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-android", version.ref = "coroutines" }
kotlinx-coroutines-test = { group = "org.jetbrains.kotlinx", name = "kotlinx-coroutines-test", version.ref = "coroutines" }
junit = { group = "junit", name = "junit", version = "4.13.2" }
androidx-test-junit = { group = "androidx.test.ext", name = "junit", version = "1.2.1" }
androidx-test-espresso = { group = "androidx.test.espresso", name = "espresso-core", version = "3.6.1" }
desugar-jdk-libs = { group = "com.android.tools", name = "desugar_jdk_libs", version = "2.1.5" }

[plugins]
android-application = { id = "com.android.application", version.ref = "agp" }
android-library = { id = "com.android.library", version.ref = "agp" }
kotlin-android = { id = "org.jetbrains.kotlin.android", version.ref = "kotlin" }
kotlin-compose = { id = "org.jetbrains.kotlin.plugin.compose", version.ref = "kotlin" }
ksp = { id = "com.google.devtools.ksp", version.ref = "ksp" }
hilt = { id = "com.google.dagger.hilt.android", version.ref = "hilt" }
```

- [ ] **Step 3: Create root build.gradle.kts**

```kotlin
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
}
```

- [ ] **Step 4: Create settings.gradle.kts**

```kotlin
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        // Sherpa ONNX AAR from local maven
        maven { url = uri("file://${projectDir}/libs/sherpa-onnx-maven") }
    }
}
rootProject.name = "MindDump"
include(":core")
include(":service")
include(":app")
```

- [ ] **Step 5: Create gradle.properties**

```properties
org.gradle.jvmargs=-Xmx4096m
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
```

- [ ] **Step 6: Create core/build.gradle.kts**

```kotlin
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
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
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
```

- [ ] **Step 7: Create service/build.gradle.kts**

```kotlin
plugins {
    alias(libs.plugins.android.library)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.hilt)
}

android {
    namespace = "com.minddump.service"
    compileSdk = 36
    defaultConfig {
        minSdk = 26
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":core"))
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.hilt.android)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.kotlinx.coroutines.android)
}
```

- [ ] **Step 8: Create app/build.gradle.kts**

```kotlin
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
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
    }
    // Sherpa model must stay STORED in APK
    androidResources {
        noCompress += "bz2"
    }
}

dependencies {
    implementation(project(":core"))
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.hilt.android)
    ksp(libs.androidx.hilt.compiler)
    implementation(libs.androidx.hilt.navigation.compose)
    implementation(libs.kotlinx.coroutines.android)
    // Sherpa ONNX AAR — downloaded at build time (see build task below)
    // implementation("mindump.local:sherpa-onnx-aar:1.12.36")
    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.junit)
    androidTestImplementation(libs.androidx.test.espresso)
}
```

Add Sherpa ONNX AAR download logic + buildWeb task same pattern as original (see `app/build.gradle.kts` of original project for the downloadSherpaOnnxAar + downloadSherpaAsrModel + buildWeb tasks).

- [ ] **Step 9: Create .gitignore**

```
/build/
app/src/main/assets/web/bundle.js
app/src/main/assets/web/bundle.css
app/src/main/assets/web/index.html
app/src/web/node_modules/
app/src/web/dist/
local.properties
*.iml
.idea/
*.aar
*.tar.bz2
```

- [ ] **Step 10: Verify structure compiles**

Run: `cd /Users/kitsch/code/anzhuo/MindDump && ./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL (may need to adjust compileSdk/versions)

- [ ] **Step 11: Initial jj commit**

```bash
cd /Users/kitsch/code/anzhuo/MindDump
jj describe -m "初始化：多模块项目脚手架"
```

---

### Task 2: :core — Room Database + Entities + DAOs

**Files:**
- Create: `core/src/main/java/com/minddump/core/data/local/FlashCapsuleEntity.kt`
- Create: `core/src/main/java/com/minddump/core/data/local/FlashCapsuleDao.kt`
- Create: `core/src/main/java/com/minddump/core/data/local/TodoItemEntity.kt`
- Create: `core/src/main/java/com/minddump/core/data/local/TodoItemDao.kt`
- Create: `core/src/main/java/com/minddump/core/data/local/CapsuleMediaItemEntity.kt`
- Create: `core/src/main/java/com/minddump/core/data/local/CapsuleMediaItemDao.kt`
- Create: `core/src/main/java/com/minddump/core/data/local/PendingRemoteDeletionEntity.kt`
- Create: `core/src/main/java/com/minddump/core/data/local/PendingRemoteDeletionDao.kt`
- Create: `core/src/main/java/com/minddump/core/data/local/ReminderEntity.kt`
- Create: `core/src/main/java/com/minddump/core/data/local/ReminderDao.kt`
- Create: `core/src/main/java/com/minddump/core/data/local/TriggerSettingsEntity.kt`
- Create: `core/src/main/java/com/minddump/core/data/local/TriggerSettingsDao.kt`
- Create: `core/src/main/java/com/minddump/core/data/local/MindDumpDatabase.kt`
- Create: `core/src/main/java/com/minddump/core/di/DatabaseModule.kt`

- [ ] **Step 1: Create all Room entities**

Port from original project:
From `FlashCapsuleEntity.kt`:
```kotlin
package com.minddump.core.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "flash_capsule")
data class FlashCapsuleEntity(
    @PrimaryKey val id: String,
    val rawJson: String?,
    val content: String,
    val contentType: String,  // "TEXT" or "TODO"
    val capsuleType: String,
    val inputMethod: String,
    val triggerSource: String?,
    val source: String?,
    val tags: String?,
    val syncStatus: String,
    val contentMode: String,
    val isDeleted: Boolean,
    val createdAt: Long,
    val updatedAt: Long,
)
```

Port remaining entities (TodoItemEntity, CapsuleMediaItemEntity, PendingRemoteDeletionEntity, ReminderEntity, TriggerSettingsEntity) from original project identically.

- [ ] **Step 2: Create all DAOs**

Port DAOs from original — each inserts, upserts, observes via Flow, deletes. Key DAOs:
- `FlashCapsuleDao` — observeActiveDesc, observeDeletedDesc, getById, insert, upsert, softDelete, hardDelete, listPendingPush, ensureJotIdentity
- `TodoItemDao` — observeByCapsuleId, insert, upsert, deleteByCapsuleId
- `CapsuleMediaItemDao` — observeByCapsuleId, insert, delete, updateAfterDownload
- `PendingRemoteDeletionDao` — insert, list, delete
- `ReminderDao` — observeActive, insert, updateStatus, listByStatus
- `TriggerSettingsDao` — observeById, getById, upsert

- [ ] **Step 3: Create MindDumpDatabase**

```kotlin
package com.minddump.core.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        FlashCapsuleEntity::class,
        TodoItemEntity::class,
        CapsuleMediaItemEntity::class,
        PendingRemoteDeletionEntity::class,
        ReminderEntity::class,
        TriggerSettingsEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
abstract class MindDumpDatabase : RoomDatabase() {
    abstract fun flashCapsuleDao(): FlashCapsuleDao
    abstract fun todoItemDao(): TodoItemDao
    abstract fun capsuleMediaItemDao(): CapsuleMediaItemDao
    abstract fun pendingRemoteDeletionDao(): PendingRemoteDeletionDao
    abstract fun reminderDao(): ReminderDao
    abstract fun triggerSettingsDao(): TriggerSettingsDao

    companion object {
        @Volatile private var instance: MindDumpDatabase? = null
        fun create(context: Context): MindDumpDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    MindDumpDatabase::class.java,
                    "minddump.db"
                ).build().also { instance = it }
            }
    }
}
```

- [ ] **Step 4: Create Hilt DatabaseModule**

```kotlin
package com.minddump.core.di

import android.content.Context
import com.minddump.core.data.local.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides @Singleton
    fun provideDatabase(@ApplicationContext ctx: Context): MindDumpDatabase =
        MindDumpDatabase.create(ctx)

    @Provides fun provideFlashCapsuleDao(db: MindDumpDatabase) = db.flashCapsuleDao()
    @Provides fun provideTodoItemDao(db: MindDumpDatabase) = db.todoItemDao()
    @Provides fun provideCapsuleMediaItemDao(db: MindDumpDatabase) = db.capsuleMediaItemDao()
    @Provides fun providePendingRemoteDeletionDao(db: MindDumpDatabase) = db.pendingRemoteDeletionDao()
    @Provides fun provideReminderDao(db: MindDumpDatabase) = db.reminderDao()
    @Provides fun provideTriggerSettingsDao(db: MindDumpDatabase) = db.triggerSettingsDao()
}
```

- [ ] **Step 5: Build and verify**

Run: `./gradlew :core:assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 3: :core — Domain Models + Repositories

**Files:**
- Create: `core/src/main/java/com/minddump/core/domain/FlashCapsule.kt`
- Create: `core/src/main/java/com/minddump/core/domain/TodoItem.kt`
- Create: `core/src/main/java/com/minddump/core/domain/CapsuleMediaItem.kt`
- Create: `core/src/main/java/com/minddump/core/domain/CaptureIntent.kt`
- Create: `core/src/main/java/com/minddump/core/domain/MediaSyncState.kt`
- Create: `core/src/main/java/com/minddump/core/data/CapsuleRepository.kt`
- Create: `core/src/main/java/com/minddump/core/data/ReminderRepository.kt`
- Create: `core/src/main/java/com/minddump/core/di/RepositoryModule.kt`

- [ ] **Step 1: Domain models**

Port FlashCapsule domain model and companions from original. Key fields: id, content, capsuleType, createdAt, updatedAt, syncStatus, etc.

```kotlin
package com.minddump.core.domain

data class FlashCapsule(
    val id: String,
    val content: String,
    val capsuleType: String,
    val tags: List<String>,
    val triggerSource: String?,
    val attributionSource: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val syncStatus: String,
    val contentMode: String,
)
```

Port TodoItem, CapsuleMediaItem, CaptureIntent, MediaSyncState similarly.

- [ ] **Step 2: CapsuleRepository**

Port CapsuleRepository from original — the full public API:
- `observeActiveDesc(): Flow<List<FlashCapsule>>`
- `observeDeletedDesc(): Flow<List<FlashCapsule>>`
- `getById(id: String): FlashCapsule?`
- `insertNew(rawContent, capsuleType, inputMethod, source): Result<String>`
- `updateExisting(id, rawContent, capsuleType): Result<String>`
- `softDeleteById(id)`
- `deleteHardById(id)`
- `restoreById(id)`
- `observeTodoItems(capsuleId): Flow<List<TodoItem>>`
- `replaceTodoItems(capsuleId, lines, capsulType)`
- `toggleTodoItemDone(itemId, isDone)`
- `observeMediaItems(capsuleId): Flow<List<CapsuleMediaItem>>`
- `removeMediaItem(mediaId)`
- `updateMediaAfterDownload(capsuleId, remotePath, localFile, mimeType, width, height, sizeBytes)`
- FNS sync helpers: `listPendingPushNoteCapsules`, `applyRemoteNoteModify`, etc.

Inject dependencies via constructor (`@Inject constructor(... dao: ..., filesDir: File, ...)`).

- [ ] **Step 3: ReminderRepository**

Port ReminderRepository.

- [ ] **Step 4: RepositoryModule (Hilt)**

```kotlin
package com.minddump.core.di

import com.minddump.core.data.CapsuleRepository
import com.minddump.core.data.ReminderRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object RepositoryModule {
    @Provides @Singleton
    fun provideCapsuleRepository(
        db: MindDumpDatabase,
        @ApplicationContext ctx: Context,
    ): CapsuleRepository {
        val app = ctx.applicationContext
        return CapsuleRepository(
            flashCapsuleDao = db.flashCapsuleDao(),
            todoItemDao = db.todoItemDao(),
            capsuleMediaItemDao = db.capsuleMediaItemDao(),
            pendingRemoteDeletionDao = db.pendingRemoteDeletionDao(),
            filesDir = app.filesDir,
        )
    }

    @Provides @Singleton
    fun provideReminderRepository(
        reminderDao: ReminderDao,
        flashCapsuleDao: FlashCapsuleDao,
    ): ReminderRepository = ReminderRepository(reminderDao, flashCapsuleDao)
}
```

- [ ] **Step 5: Build and verify**

Run: `./gradlew :core:assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 4: :core — Settings + Trigger System

**Files:**
- Create: `core/src/main/java/com/minddump/core/settings/TriggerSettings.kt`
- Create: `core/src/main/java/com/minddump/core/settings/TriggerSettingsStore.kt`
- Create: `core/src/main/java/com/minddump/core/settings/TriggerSettingsEntity.kt` (already exists from Task 2)
- Create: `core/src/main/java/com/minddump/core/trigger/domain/TriggerManager.kt`
- Create: `core/src/main/java/com/minddump/core/trigger/domain/TriggerRouter.kt`
- Create: `core/src/main/java/com/minddump/core/trigger/data/TriggerRouterImpl.kt`
- Create: `core/src/main/java/com/minddump/core/trigger/data/VolumeKeyTriggerManager.kt`
- Create: `core/src/main/java/com/minddump/core/model/TriggerEvent.kt`

- [ ] **Step 1: TriggerSettings domain model + store**

Port TriggerSettings data class with all fields:
```kotlin
package com.minddump.core.settings

data class TriggerSettings(
    val isVolumeTriggerEnabled: Boolean = false,
    val longPressThresholdMs: Long = 650L,
    val volumeTriggerKey: VolumeTriggerKey = VolumeTriggerKey.VOLUME_DOWN,
    val volumeHoldAutorecordArmMs: Long = 0L,
    val showSmartSidebarHandle: Boolean = false,
    val enableFnsSync: Boolean = false,
    val fnsServerUrl: String = "",
    val fnsVault: String = "",
    val fnsToken: String = "",
    val syncMode: FnsSyncMode = FnsSyncMode.REALTIME_WS,
    val notePathPrefix: String = "MindDump/",
    val fnsClientDeviceName: String = "",
    val fnsAutoSyncOnHomeOpen: Boolean = false,
    val fnsAutoSyncOnEditorOpen: Boolean = false,
    val fnsPeriodicSyncIntervalSeconds: Int = 0,
    val multiFileFormat: String = "jot-{date}.md",
    val enableTagsInFrontmatter: Boolean = false,
    val useFixedTag: Boolean = false,
    val fixedTag: String = "",
)
```

Port TriggerSettingsStore:
- `settingsFlow: Flow<TriggerSettings>` from Room DAO
- `updateSettings(json: String)` → parse JSON, diff, write to Room
- Individual setters for convenience (`setVolumeTriggerEnabled`, etc.)
- `importFnsServiceConfigFromJson(json: String)`

Also port VolumeTriggerKey enum and FnsSyncMode enum.

- [ ] **Step 2: Trigger system**

Port TriggerEvent:
```kotlin
data class TriggerEvent(
    val source: TriggerSource,
    val traceId: String,
)
enum class TriggerSource { VOLUME_KEY, NOTIFICATION, TILE, SMART_SIDEBAR }
```

Port VolumeKeyTriggerManager (press state machine) and TriggerRouterImpl.

- [ ] **Step 3: Hilt modules for settings + triggers**

Add provides to `RepositoryModule.kt` or create separate `SettingsModule.kt`.

- [ ] **Step 4: Build**

Run: `./gradlew :core:assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 5: :core — FNS Sync Engine

**Files:**
- Create: `core/src/main/java/com/minddump/core/sync/FnsSyncLog.kt`
- Create: `core/src/main/java/com/minddump/core/sync/core/FnsSyncOrchestrator.kt`
- Create: `core/src/main/java/com/minddump/core/sync/core/FnsNoteSyncCursorStore.kt`
- Create: `core/src/main/java/com/minddump/core/sync/core/FnsFileSyncCursorStore.kt`
- Create: `core/src/main/java/com/minddump/core/sync/core/FnsRealtimeSyncScheduler.kt`
- Create: `core/src/main/java/com/minddump/core/sync/core/JotBlock.kt`
- Create: `core/src/main/java/com/minddump/core/sync/core/JotBlockCodec.kt`
- Create: `core/src/main/java/com/minddump/core/sync/core/JotFileCache.kt`
- Create: `core/src/main/java/com/minddump/core/sync/core/JotSyncPaths.kt`
- Create: `core/src/main/java/com/minddump/core/sync/ws/FnsWebSocketTransport.kt`
- Create: `core/src/main/java/com/minddump/core/sync/ws/FnsWsClientIdentity.kt`
- Create: `core/src/main/java/com/minddump/core/sync/ws/FnsWsUrlBuilder.kt`
- Create: `core/src/main/java/com/minddump/core/sync/ws/FnsNotePathPrefix.kt`
- Create: `core/src/main/java/com/minddump/core/sync/ws/FnsWebSocketSecExtensionsSanitizerInterceptor.kt`
- Create: `core/src/main/java/com/minddump/core/sync/protocol/FnsBinaryFrameCodec.kt`
- Create: `core/src/main/java/com/minddump/core/sync/protocol/FnsFileSyncAction.kt`
- Create: `core/src/main/java/com/minddump/core/sync/protocol/FnsHash32.kt`
- Create: `core/src/main/java/com/minddump/core/sync/protocol/FnsWsFrame.kt`

- [ ] **Step 1: Port sync protocol files**

All from original project's `feature/sync/protocol/` — these are pure data classes and codecs, no dependencies on other modules.

- [ ] **Step 2: Port WebSocket transport**

Port FnsWebSocketTransport, FnsWsClientIdentity, FnsWsUrlBuilder, sanitizer interceptor. Key API:
```kotlin
class FnsWebSocketTransport @Inject constructor(
    private val okHttpClient: OkHttpClient,
) {
    suspend fun <T> withAuthorizedSession(
        httpBaseUrl, vault, token, syncRunId, clientIdentity,
        block: suspend (send: (action: String, payload: String) -> Boolean) -> T,
    ): T
    fun sendBytes(data: ByteArray, logPrefix: String): Boolean
    fun addIncomingFrameListener(listener): Closeable
    fun addBinaryFrameListener(listener): Closeable
}
```

- [ ] **Step 3: Port sync orchestrator**

Port `FnsSyncOrchestrator` with key changes per design:
- Remove `maintainPresenceUntilCancelled()` (no more persistent WS)
- `syncNow()` does push+PULL+close (same as before but without presence)
- `resetCursorsAndSync()` same
- All push/pull/attachment sync logic same as original

- [ ] **Step 4: Port sync schedulers/cursors**

Port `FnsNoteSyncCursorStore`, `FnsFileSyncCursorStore` (DataStore-based), `FnsRealtimeSyncScheduler` (debounced push).

- [ ] **Step 5: Hilt module**

Add provides for `FnsWebSocketTransport`, `FnsSyncOrchestrator`, `FnsRealtimeSyncScheduler`.

- [ ] **Step 6: Build**

Run: `./gradlew :core:assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 6: :core — Voice Capture

**Files:**
- Create: `core/src/main/java/com/minddump/core/voice/SherpaOfflineVoiceCapture.kt`
- Create: `core/src/main/java/com/minddump/core/voice/VoiceRecordingPcmToWav.kt`

- [ ] **Step 1: Port SherpaOfflineVoiceCapture**

```kotlin
package com.minddump.core.voice

class SherpaOfflineVoiceCapture @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun isModelInstalled(): Boolean
    suspend fun ensureEngineLoaded(): Boolean
    fun startRecording(
        onPartialText, onFinalText, onError,
        onInputLevel, onInputPcmSamples, pcmOutputFile,
    ): Boolean
    fun startContinuousRecording(...): Boolean
    fun stopRecording()
    fun release()
}
```

Same API as original, injectable via Hilt.

- [ ] **Step 2: Create VoiceModule**

```kotlin
@Module
@InstallIn(SingletonComponent::class)
object VoiceModule {
    @Provides @Singleton
    fun provideSherpaVoiceCapture(@ApplicationContext ctx: Context): SherpaOfflineVoiceCapture =
        SherpaOfflineVoiceCapture(ctx)
}
```

- [ ] **Step 3: Build**

Run: `./gradlew :core:assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 7: :service — AndroidManifest + Hilt + Accessibility Service + Notifications

**Files:**
- Create: `service/src/main/AndroidManifest.xml`
- Create: `service/src/main/java/com/minddump/service/ServiceModule.kt`
- Create: `service/src/main/java/com/minddump/service/VolumeKeyAccessibilityService.kt`
- Create: `service/src/main/java/com/minddump/service/TriggerNotificationEntry.kt`
- Create: `service/src/main/java/com/minddump/service/FallbackTileService.kt`
- Create: `service/src/main/java/com/minddump/service/BootCompletedReceiver.kt`
- Create: `service/src/main/java/com/minddump/service/CapsuleReminderReceiver.kt`
- Create: `service/src/main/java/com/minddump/service/ReminderNotificationHelper.kt`
- Create: `service/src/main/java/com/minddump/service/ReminderScheduler.kt`
- Create: `service/src/main/java/com/minddump/service/ReminderDndHelper.kt`

- [ ] **Step 1: Create AndroidManifest.xml for :service**

```xml
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
    <uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
    <uses-permission android:name="android.permission.RECEIVE_BOOT_COMPLETED" />
    <uses-permission android:name="android.permission.SYSTEM_ALERT_WINDOW" />
    <uses-permission android:name="android.permission.VIBRATE" />
    <uses-permission android:name="android.permission.SCHEDULE_EXACT_ALARM" />
    <uses-permission android:name="android.permission.USE_FULL_SCREEN_INTENT" />

    <application>
        <service
            android:name=".VolumeKeyAccessibilityService"
            android:enabled="true"
            android:exported="false"
            android:label="@string/accessibility_service_label"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data android:name="android.accessibilityservice"
                android:resource="@xml/volume_key_accessibility_service" />
        </service>

        <service
            android:name=".FallbackTileService"
            android:enabled="true"
            android:exported="true"
            android:label="@string/tile_service_label"
            android:permission="android.permission.BIND_QUICK_SETTINGS_TILE">
            <intent-filter>
                <action android:name="android.service.quicksettings.action.QS_TILE" />
            </intent-filter>
        </service>

        <receiver android:name=".BootCompletedReceiver" android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.BOOT_COMPLETED" />
            </intent-filter>
        </receiver>

        <receiver android:name=".CapsuleReminderReceiver" android:exported="false" />
    </application>
</manifest>
```

- [ ] **Step 2: ServiceModule (Hilt)**

```kotlin
package com.minddump.service

import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

@Module
@InstallIn(SingletonComponent::class)
object ServiceModule {
    // Any service-specific bindings
}
```

- [ ] **Step 3: Port VolumeKeyAccessibilityService**

Port from original with `@AndroidEntryPoint`:
```kotlin
@AndroidEntryPoint
class VolumeKeyAccessibilityService : AccessibilityService() {
    @Inject lateinit var settingsStore: TriggerSettingsStore
    // ... same logic as original
}
```

- [ ] **Step 4: Port TriggerNotificationEntry**

Port from original (notification channels, wake fallback, boot recovery notification).

- [ ] **Step 5: Port remaining service files**

Port FallbackTileService, BootCompletedReceiver, CapsuleReminderReceiver, ReminderNotificationHelper, ReminderScheduler, ReminderDndHelper.

- [ ] **Step 6: Create accessibility service XML config**

`service/src/main/res/xml/volume_key_accessibility_service.xml`:
```xml
<accessibility-service
    xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeAllMask"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:canRequestFilterKeyEvents="true"
    android:notificationTimeout="100" />
```

- [ ] **Step 7: Build**

Run: `./gradlew :service:assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 8: :service — CapsuleOverlayController + SmartSidebarOverlayController

**Files:**
- Create: `service/src/main/java/com/minddump/service/overlay/CapsuleOverlayController.kt`
- Create: `service/src/main/java/com/minddump/service/overlay/CapsuleOverlayMode.kt`
- Create: `service/src/main/java/com/minddump/service/overlay/CapsuleOverlayShowResult.kt`
- Create: `service/src/main/java/com/minddump/service/overlay/CapsuleOverlayContent.kt` (Compose UI)
- Create: `service/src/main/java/com/minddump/service/overlay/CapsuleOverlayUiState.kt`
- Create: `service/src/main/java/com/minddump/service/overlay/SmartSidebarOverlayController.kt`
- Create: `service/src/main/java/com/minddump/service/sidebar/SmartSidebarSlot.kt`
- Create: `service/src/main/java/com/minddump/service/sidebar/SmartSidebarSlotStore.kt`
- Create: `service/src/main/java/com/minddump/service/sidebar/SmartSidebarLog.kt`
- Create: `service/src/main/java/com/minddump/service/sidebar/AddSmartSidebarSlotActivity.kt`

- [ ] **Step 1: Port CapsuleOverlayController (SIMPLIFIED)**

Per design decision, the overlay is simplified to: single text input + save button + voice button.

```kotlin
class CapsuleOverlayController @Inject constructor(
    private val capsuleRepository: CapsuleRepository,
) {
    private var composeView: ComposeView? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val uiState = mutableStateOf(OverlayUiState())

    fun show(service: AccessibilityService, traceId: String, sourceLabel: String): CapsuleOverlayShowResult

    fun hide()
    fun dispose()

    private fun attach(service: AccessibilityService): CapsuleOverlayShowResult
    private fun performSave(service: AccessibilityService)
}
```

Overlay Content (CapsuleOverlayContent.kt):
```kotlin
// Simplified: TextField + type picker buttons + voice button + save button
// No todo rows, no complex state
// Uses MindDumpTheme
```

- [ ] **Step 2: Port SmartSidebarOverlayController**

Port from original (WindowManager View-based). Same implementation — handle + panel with app shortcut grid. No changes needed.

- [ ] **Step 3: Port sidebar slot store + picker**

Port SmartSidebarSlotStore, SmartSidebarSlot, AddSmartSidebarSlotActivity.

- [ ] **Step 4: Build**

Run: `./gradlew :service:assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 9: :service — Boot Recovery

**Files:**
- Create: `service/src/main/java/com/minddump/service/a11y/recovery/BootRecoveryCoordinator.kt`
- Create: `service/src/main/java/com/minddump/service/a11y/recovery/BootRecoveryStateStore.kt`
- Create: `service/src/main/java/com/minddump/service/a11y/recovery/model/RecoveryState.kt`
- Create: `service/src/main/java/com/minddump/service/settings/AccessibilityStatusChecker.kt`
- Create: `service/src/main/java/com/minddump/service/settings/OverlayPermissionHelper.kt`
- Create: `service/src/main/java/com/minddump/service/settings/AutostartPermissionHelper.kt`

- [ ] **Step 1: Port from original**

All files ported directly from original project's `a11y/recovery/` + `settings/` helper classes.

- [ ] **Step 2: Build**

Run: `./gradlew :service:assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 10: :app — MainActivity + WebView + JSBridge

**Files:**
- Create: `app/src/main/AndroidManifest.xml`
- Create: `app/src/main/java/com/minddump/app/MindDumpApp.kt`
- Create: `app/src/main/java/com/minddump/app/MainActivity.kt`
- Create: `app/src/main/java/com/minddump/app/web/MindDumpWebBridge.kt`
- Create: `app/src/main/java/com/minddump/app/web/MindDumpWebView.kt`
- Create: `app/src/main/java/com/minddump/app/app/navigation/RouteConstants.kt`

- [ ] **Step 1: MindDumpApp**

```kotlin
package com.minddump.app

import android.app.Application
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class MindDumpApp : Application()
```

- [ ] **Step 2: app/AndroidManifest.xml**

Port from original with Hilt:
- MainActivity (`@AndroidEntryPoint`)
- ShareIngressActivity
- permissions: INTERNET, RECORD_AUDIO, CAMERA, POST_NOTIFICATIONS, SYSTEM_ALERT_WINDOW, etc.

- [ ] **Step 3: MindDumpWebBridge**

Port with TWO additions:
1. `getSettings()` → returns JSON of all settings
2. `updateSettings(json)` → writes via TriggerSettingsStore

Plus all existing capsule CRUD + todo + media methods from original.

Key new methods:
```kotlin
@JavascriptInterface
fun getSettings(callback: (String) -> Unit) {
    scope.launch {
        val settings = settingsStore.settingsFlow.first()
        callback(settingsToJson(settings).toString())
    }
}

@JavascriptInterface
fun updateSettings(json: String, callback: (String) -> Unit) {
    scope.launch {
        settingsStore.updateSettings(json)
        callback("{}")
    }
}
```

Remove `pickMedia` (not needed for initial scope) and simplify bridge.

- [ ] **Step 4: MindDumpWebView Compose component**

Same as original — `AndroidView` with WebView config, JS enabled, DOM storage, JSBridge injection.

- [ ] **Step 5: MainActivity**

Port from original:
- `onCreate` → init WebView SPA
- `onNewIntent` → navigation handling
- Handle trigger intents → emit to WebView via bridge
- Lock screen presentation flags

- [ ] **Step 6: Build**

Run: `./gradlew :app:assembleDebug`
Expected: BUILD SUCCESSFUL (SPA may not be built yet)

---

### Task 11: :app — Svelte SPA

**Files:**
- Create: `app/src/web/package.json`
- Create: `app/src/web/svelte.config.js`
- Create: `app/src/web/vite.config.ts`
- Create: `app/src/web/tsconfig.json`
- Create: `app/src/web/src/main.ts`
- Create: `app/src/web/src/App.svelte`
- Create: `app/src/web/src/routes/Home.svelte`
- Create: `app/src/web/src/routes/Editor.svelte`
- Create: `app/src/web/src/routes/Capture.svelte`
- Create: `app/src/web/src/routes/Settings.svelte`
- Create: `app/src/web/src/bridge/native.ts`
- Create: `app/src/web/src/stores/appStore.ts`
- Create: `app/src/web/src/stores/editorStore.ts`
- Create: `app/src/web/src/styles/global.css`

- [ ] **Step 1: Scaffold Svelte project**

Copy from original `app/src/web/`:
- package.json with svelte + vite deps
- svelte.config.js
- vite.config.ts (output to `../main/assets/web/`)

```ts
// vite.config.ts
import { svelte } from '@sveltejs/vite-plugin-svelte'
import { defineConfig } from 'vite'

export default defineConfig({
  plugins: [svelte()],
  build: {
    outDir: '../main/assets/web',
    emptyOutDir: true,
  },
})
```

- [ ] **Step 2: Create native.ts bridge**

Port from original with additions for settings:

```typescript
// Add to existing Native export:
getSettings(): Promise<SettingsJson>
updateSettings(json: SettingsJson): Promise<void>
```

```typescript
interface SettingsJson {
  isVolumeTriggerEnabled: boolean
  longPressThresholdMs: number
  volumeTriggerKey: 'volume_down' | 'volume_up'
  volumeHoldAutorecordArmMs: number
  showSmartSidebarHandle: boolean
  enableFnsSync: boolean
  fnsServerUrl: string
  fnsVault: string
  fnsToken: string
  // ... all settings fields
}
```

- [ ] **Step 3: Port existing Svelte routes**

Port from original:
- `App.svelte` — hash-based router (switch between Home, Editor, Capture, Settings)
- `Home.svelte` — capsule list by date
- `Editor.svelte` — rich markdown editor
- `Capture.svelte` — full-page quick capture
- All sub-components from original

- [ ] **Step 4: Create Settings.svelte page**

```svelte
<script lang="ts">
  import { onMount } from 'svelte'
  import { Native } from '../bridge/native'

  let settings = { ... }

  onMount(async () => {
    settings = await Native.getSettings()
  })

  async function save() {
    await Native.updateSettings(settings)
  }
</script>

<div class="settings-page">
  <h1>Settings</h1>

  <!-- Volume Trigger -->
  <section>
    <h2>Volume Key Trigger</h2>
    <label>
      <input type="checkbox" bind:checked={settings.isVolumeTriggerEnabled} />
      Enable volume key trigger
    </label>
    <label>
      Long press threshold: {settings.longPressThresholdMs}ms
      <input type="range" bind:value={settings.longPressThresholdMs} min="200" max="2000" />
    </label>
    <label>
      Trigger key:
      <select bind:value={settings.volumeTriggerKey}>
        <option value="volume_down">Volume Down</option>
        <option value="volume_up">Volume Up</option>
      </select>
    </label>
  </section>

  <!-- Smart Sidebar -->
  <section>
    <h2>Smart Sidebar</h2>
    <label>
      <input type="checkbox" bind:checked={settings.showSmartSidebarHandle} />
      Show handle
    </label>
  </section>

  <!-- FNS Sync -->
  <section>
    <h2>FNS Sync</h2>
    <label>Server URL: <input type="text" bind:value={settings.fnsServerUrl} /></label>
    <label>Vault: <input type="text" bind:value={settings.fnsVault} /></label>
    <label>Token: <input type="password" bind:value={settings.fnsToken} /></label>
  </section>

  <button on:click={save}>Save Settings</button>
</div>
```

- [ ] **Step 5: Build SPA**

```bash
cd app/src/web && npm ci && npm run build
```

Verify output files exist in `app/src/main/assets/web/`.

- [ ] **Step 6: Build full app**

Run: `./gradlew :app:assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 12: :app — Share Ingress + Voice Test Page + Sherpa Model Installer

**Files:**
- Create: `app/src/main/java/com/minddump/app/share/ShareIngressActivity.kt`
- Create: `app/src/main/java/com/minddump/app/share/data/SharedMediaImporter.kt`
- Create: `app/src/main/java/com/minddump/app/share/domain/ShareIntentParser.kt`
- Create: `app/src/main/java/com/minddump/app/share/domain/SaveSharedPayloadUseCase.kt`
- Create: `app/src/main/java/com/minddump/app/settings/speech/SherpaOnnxModelInstaller.kt`

- [ ] **Step 1: Port share ingress**

Port ShareIngressActivity + helpers from original.

- [ ] **Step 2: Port model installer**

Port SherpaOnnxModelInstaller (handles downloading/extracting the ~50MB model).

- [ ] **Step 3: Add voice test UI to Settings.svelte**

Add a voice test section:
```
Voice Test:
[ Start Recording ] [ Stop ]
Transcription: ...
```

Controlled via:
```typescript
let isRecording = false
let partialText = ''
let voiceLevel = 0

Native.on('voicePartial', (p: any) => { partialText = p.text })
Native.on('voiceLevel', (p: any) => { voiceLevel = p.level })

async function startRecording() {
  isRecording = true
  await Native.startVoiceCapture()
}

async function stopRecording() {
  isRecording = false
  const result = await Native.stopVoiceCapture()
  partialText = result.text
}
```

- [ ] **Step 4: Add startVoiceCapture/stopVoiceCapture to MindDumpWebBridge**

```kotlin
@JavascriptInterface
fun startVoiceCapture(callback: (String) -> Unit) {
    scope.launch {
        val ok = sherpaVoiceCapture.startRecording(
            onPartialText = { text ->
                emit("voicePartial", """{"text":"${escapeJson(text)}"}""")
            },
            onFinalText = { text -> callback("""{"text":"${escapeJson(text)}"}""") },
            onError = { callback("""{"error":"recording_failed"}""") },
        )
        if (!ok) callback("""{"error":"init_failed"}""")
    }
}

@JavascriptInterface
fun stopVoiceCapture(callback: (String) -> Unit) {
    sherpaVoiceCapture.stopRecording()
    // onFinalText callback will fire
}
```

- [ ] **Step 5: Build**

Run: `./gradlew assembleDebug`
Expected: BUILD SUCCESSFUL

---

### Task 13: Skills Migration + CLAUDE.md

**Files:**
- Create: `/Users/kitsch/code/anzhuo/MindDump/.claude/CLAUDE.md`
- Copy: skills from `/Users/kitsch/code/MindDump/.claude/skills/`

- [ ] **Step 1: Copy skills**

```bash
cp -r /Users/kitsch/code/MindDump/.claude/skills /Users/kitsch/code/anzhuo/MindDump/.claude/skills
```

- [ ] **Step 2: Create CLAUDE.md**

```markdown
# MindDump

## Architecture
- Three-module: `:core` (data/sync/voice), `:service` (A11y/overlay), `:app` (WebView SPA)
- Hilt DI across all modules
- Svelte SPA in WebView for all UI except overlay/sidebar (native)
- FNS sync via WebSocket (foreground only)
- Sherpa-ONNX offline voice recognition
- jj (Jujutsu) for version control

## Dotfiles
- `.jj/` — jj repo data
- `.claude/` — Claude skills + CLAUDE.md

## Build
```bash
# Build SPA first
cd app/src/web && npm ci && npm run build
# Build Android
./gradlew assembleDebug
```

## Key Modules
- `:core` — Room DB, repositories, FNS sync engine, Sherpa voice, settings store
- `:service` — VolumeKeyA11yService, overlays, notifications, reminders
- `:app` — MainActivity, WebView, JSBridge, ShareIngress, Svelte SPA
```

- [ ] **Step 3: jj commit**

```bash
cd /Users/kitsch/code/anzhuo/MindDump
jj new
jj describe -m "功能：完成多模块架构重写"
```

---

### Task 14: Integration + Self-Review

- [ ] **Step 1: Walk through all data flows**

Verify each flow from the design doc:
1. Volume key trigger → overlay → save → WebView refresh
2. FNS sync → foreground syncNow → push → pull → WS close
3. Settings change → WebView → JSBridge → Room → Flow → Service
4. Voice recording → WebView → JSBridge → Sherpa → partial results → WebView

- [ ] **Step 2: Check module boundaries**

Verify:
- `:service` does not import anything from `:app`
- `:core` has no Android UI dependencies
- All Hilt modules properly scoped

- [ ] **Step 3: Verify jj status**

```bash
jj log
jj status
```
