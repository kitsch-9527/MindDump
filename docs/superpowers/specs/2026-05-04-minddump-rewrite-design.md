# MindDump Rewrite Design

## Overview

Rewrite MindDump preserving: keep-alive (notification + boot receiver + accessibility service), volume-key accessibility trigger, smart sidebar overlay, FNS data sync, and Sherpa-ONNX voice capture. Page UI moves to WebView SPA (Svelte). Settings pages also move to WebView.

Core constraints:
- Background battery/performance must be minimal
- Overlay and sidebar response speed must be instant (<100ms)
- Voice recording and input must work offline

## Architecture

### Module Structure

Three Gradle modules following KISS + Unix philosophy (each module does one thing):

```
:core     — Data layer, no UI dependencies
:service  — System services, no WebView
:app      — Main process UI (WebView SPA + JSBridge)
```

```
MindDump/
├── .jj/
├── .claude/
│   └── skills/
├── settings.gradle.kts
├── build.gradle.kts
├── gradle.properties
├── gradle/
├── core/
│   ├── build.gradle.kts
│   └── src/main/java/...
├── service/
│   ├── build.gradle.kts
│   └── src/main/java/...
├── app/
│   ├── build.gradle.kts
│   ├── src/main/
│   │   ├── java/...
│   │   ├── AndroidManifest.xml
│   │   └── assets/web/
│   └── src/web/
│       ├── svelte.config.js
│       ├── vite.config.ts
│       └── src/
│           ├── main.ts
│           ├── routes/             # Home, Editor, Capture, Settings
│           ├── components/
│           ├── stores/
│           ├── bridge/
│           └── styles/
└── docs/
    └── superpowers/
        └── specs/
```

### Module Dependency Diagram

```
┌──────────────────────────────────────────────┐
│ :app (WebView + JSBridge + Share)            │
│   MainActivity                               │
│   MindDumpWebBridge                          │
│   ShareIngressActivity                       │
│   Svelte SPA (hash-based SPA routing)        │
│   Hilt AppModule + RepositoryModule          │
└─────────────┬────────────────────────────────┘
              │ @Inject
┌─────────────▼────────────────────────────────┐
│ :core (Data + Business Logic)                │
│   Room DB (Entities, DAOs, Database)         │
│   Repositories (Capsule, Reminder)           │
│   Domain Models (FlashCapsule, TodoItem)     │
│   FnsSyncOrchestrator (WS sync engine)       │
│   SherpaOfflineVoiceCapture (offline ASR)    │
│   TriggerSettingsStore (JSON → Room → Flow)  │
│   TriggerManager / TriggerRouter             │
│   Hilt @Module                               │
└─────────────┬────────────────────────────────┘
              │ @Inject
┌─────────────▼────────────────────────────────┐
│ :service (Background Process)                │
│   VolumeKeyAccessibilityService              │
│   CapsuleOverlayController (native Compose)  │
│   SmartSidebarOverlayController (native View)│
│   TriggerNotificationEntry                   │
│   BootCompletedReceiver                      │
│   CapsuleReminderReceiver                    │
│   FallbackTileService                        │
│   Hilt @AndroidEntryPoint                    │
└──────────────────────────────────────────────┘
```

## Key Decisions

### 1. Hash-based SPA Routing
- Loaded from `file:///android_asset/web/index.html`, no HTTP server available
- Hash (`#/home`, `#/editor/{id}`, `#/capture`, `#/settings`) is the only viable option on file:// protocol
- Svelte components conditionally rendered based on hash

### 2. Hilt DI Across Modules
- `:core` exposes Hilt `@Module` with `@Provides` for repository, settings, sync, voice
- `:app` and `:service` each use `@HiltAndroidApp` / `@AndroidEntryPoint` to consume
- Single DI graph shared via Hilt's `@Singleton` scoping

### 3. JSON Settings Channel (2 bridge methods)
- `getSettings()` returns complete settings JSON
- `updateSettings(json)` writes entire settings blob
- TriggerSettingsStore stores to Room DB, emits via Flow
- Service layer subscribes to settings Flow for runtime updates (threshold, sidebar toggle, etc.)
- New settings fields require no bridge changes — only WebView form + Kotlin data class

### 4. Native Overlay + Sidebar
- Overlay: Compose `TYPE_ACCESSIBILITY_OVERLAY` with minimal text input + save + voice button
- Sidebar: `TYPE_ACCESSIBILITY_OVERLAY` WindowManager View hierarchy
- Both exclude WebView to guarantee <10ms response time
- Overlay saves via Repository into Room, emits "dataChanged" to WebView

### 5. Voice: Sherpa-ONNX Only (Drop Google SpeechRecognizer)
- Single offline ASR engine: Sherpa-ONNX SenseVoice (50MB model)
- `:core` provides `SherpaOfflineVoiceCapture` injectable via Hilt
- Voice test UI in WebView: start/stop via JSBridge, results/level via callbacks
- No network dependency for voice recognition

### 6. FNS Sync: WS on Foreground Only
- `FnsSyncOrchestrator.syncNow()` establishes WS connection, pushes/pulls, then disconnects
- `maintainPresenceUntilCancelled` removed (no persistent WS)
- `FnsRealtimeSyncScheduler.scheduleDebouncedPush()` triggers syncNow() after local edits
- Periodic sync via WorkManager (minimum 15min interval) when app is in background
- Sync triggers: app foreground, after save, manual pull-to-refresh

### 7. Simplified Overlay
- Overlay input: single text field + save button + voice record button
- Capsule type selection, todo items, rich editing → handled in WebView Editor page
- Lower friction for quick capture; full editing deferred to SPA

## Data Flows

### Volume Key Trigger
```
Long press → A11yService.onKeyEvent() → TriggerManager → TriggerEvent
  ↓
CapsuleOverlayController.show() (native overlay, <10ms)
  ↓ user saves
CapsuleRepository.save()
  ↓
FnsRealtimeSyncScheduler.scheduleDebouncedPush() (debounced 1.5s)
WebView.emit("dataChanged") → Svelte store → refresh list
```

### FNS Sync
```
App foreground → syncNow()
  ↓
WebSocket connect → NoteSync request (with cursor) → push pendings → pull changes
  ↓
NoteSyncEnd → FileSyncEnd → WebSocket disconnect
  ↓
Cursor persisted, DB updated, WebView restores UI on next read
```

### Voice Recording
```
WebView button → JSBridge startVoiceCapture()
  ↓
SherpaOfflineVoiceCapture.startRecording()
  → AudioRecord (16kHz, PCM16)
  → Sherpa-ONNX decode loop
  → partial text via Native.emit("voicePartial")
  → level via Native.emit("voiceLevel")
  ↓
JSBridge stopVoiceCapture() → final text returned → WebView fills editor
```

### Settings Sync
```
WebView settings form → updateSettings(json)
  ↓
JSBridge → MindDumpWebBridge → TriggerSettingsStore.upsert()
  ↓
Room DB write → settingsFlow emit
  → Service Flow.collect → apply threshold, sidebar toggle
  → Next syncNow() reads new config
```

## JSBridge Contract

### API (JS → Native)

| Method | Params | Returns |
|--------|--------|---------|
| `getSettings()` | — | `CompleteSettingsJson` |
| `updateSettings(json)` | `String` (JSON) | `{}` |
| `getCapsuleDates(filter?)` | `String?` | `string[]` |
| `getCapsulesByDate(date, filter?)` | `String, String?` | `CapsuleJson[]` |
| `getCapsule(id)` | `String` | `CapsuleJson?` |
| `saveCapsule(json)` | `String` | `{id: string}` |
| `deleteCapsule(id)` | `String` | `{}` |
| `restoreCapsule(id)` | `String` | `{}` |
| `startVoiceCapture()` | — | `{ok: boolean}` |
| `stopVoiceCapture()` | — | `{text: string}` |
| `pickMedia()` | — | `MediaItem[]` |

### Events (Native → JS)

| Event | Payload | When |
|-------|---------|------|
| `navigate` | `{page, id?}` | Navigate SPA from native |
| `dataChanged` | `{reason}` | DB data changed, refresh |
| `trigger` | `{source, traceId}` | Volume key triggered |
| `voicePartial` | `{text}` | Real-time ASR result |
| `voiceLevel` | `{level}` | Recording level 0..1 |

## Battery & Performance Design

- `:service` process: no WebView = no Chromium overhead (~50MB+ saved)
- Foreground notification keeps service alive but no persistent WS connection
- WS connect only for sync bursts then disconnect
- Sync scheduled via WorkManager when background (minimum interval: 15min)
- Voice recording only active when user explicitly triggers it, no background mic
- Overlay detached (View removed from WindowManager) after save/close — zero memory when hidden
- Room DB queries via Flow with backpressure
- Sherpa-ONNX model loaded on first voice capture, released after capture completes

## Module Boundaries Summary

### :core belongs to
- Room DB + DAOs + Entities
- All repositories
- FNS sync orchestrator + WS transport
- Sherpa-ONNX voice engine wrapper
- Settings store
- Trigger manager + router
- Domain models

### :service depends on
- `:core` for data access
- Nothing else — no WebView, no Compose UI beyond overlay

### :app depends on
- `:core` for data access
- Hilt for dependency injection
- Svelte SPA (built separately, bundled into assets)
