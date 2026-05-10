# WebView Refactor: Home, Editor, Quick Capture

**Date:** 2026-05-04
**Status:** Approved

## Scope

Migrate three surfaces from native Jetpack Compose to Web (Svelte SPA in WebView):

| Surface | Current | Target |
|---------|---------|--------|
| Home (capsule list) | `FlashNoteListScreen.kt` (815 lines) | `Home.svelte` |
| Editor | `FlashNoteInAppEditorScaffold.kt` + `FlashNoteViewModel.kt` (1717 lines) | `Editor.svelte` + `RichMarkdownField.svelte` |
| Quick Capture | `QuickCaptureInputBar.kt` + Capture route | `Capture.svelte` |

Settings page stays native Compose.

## Technology Decisions

| Decision | Choice | Rationale |
|----------|--------|-----------|
| Integration | WebView hybrid (A) | Native capabilities (Room DB, Sherpa ONNX voice, volume key, accessibility, share ingress) cannot be replaced |
| Web framework | Svelte | Minimal runtime bundle, fastest WebView cold start |
| Asset loading | Built-in `app/src/main/assets/web/` | Offline-first required; hot update can be added later |
| JSBridge | `@JavascriptInterface` (A), evolve to event bus later | Simplest; fine-grained entity operations |
| Web routing | Hash SPA (`#/home`, `#/editor/:id`, `#/capture`) | Single HTML, single WebView, state retained across navigations |
| Web source location | `app/src/web/` (same repo) | Versioning stays in sync with native |
| Build integration | Gradle `exec` task runs `npm ci && npm run build` | Minimal CI change |
| Data pagination | Date-indexed lazy loading | Matches existing day-grouped UI |
| Data flow | Pull for reads, event-push for native-initiated changes | Covers both user actions and background sync/trigger scenarios |
| WebView instances | Per-Activity instance + Application pre-warm | Avoids cross-Activity WebView leaks |
| Migration strategy | Big-bang, single PR | User preference |
| Todo logic | Stays native, JSBridge calls | Existing CapsuleRepository unchanged |
| Editor implementation | Port `rich-markdown-field.ts` from obsidian-jot-plugin | Proven contenteditable WYSIWYG, no third-party dependency |
| Capsule type visuals | Port from `CapsuleUiTokens.kt` / `CapsuleTypeVisuals.kt` | Preserve existing color system |

## Architecture

```
Android Shell
├── MainActivity → WebView (SPA: #/home, #/editor, #/capture)
├── OverlayActivity → WebView (#/capture)
│
├── MindDumpWebBridge (@JavascriptInterface)
│   ├── Capsule CRUD (getDates, getByDate, get, save, delete, restore)
│   ├── Todo CRUD (add, update, toggle, delete, reorder)
│   ├── Media (pick, upload, delete)
│   └── Events (dataChanged, trigger)
│
└── Existing Native Layer (unchanged)
    ├── CapsuleRepository
    ├── FlashNoteViewModel (todo logic only)
    ├── MindDumpDatabase (Room)
    ├── TriggerRouter / VolumeKeyTriggerManager
    ├── FnsSyncOrchestrator
    └── TriggerSettingsStore
```

## Source Layout

```
app/src/
├── web/                              # Svelte source
│   ├── package.json
│   ├── vite.config.ts
│   ├── svelte.config.js
│   ├── tsconfig.json
│   └── src/
│       ├── main.ts                   # SPA entry, hash router
│       ├── routes/                   # Home.svelte, Editor.svelte, Capture.svelte
│       ├── components/               # CapsuleList, CapsuleCard, RichMarkdownField,
│       │                               EditorToolbar, AttachmentTray, TodoSection,
│       │                               CapsuleTypePicker, SearchBar, QuickInputBar
│       ├── stores/                   # capsuleStore.ts, editorStore.ts
│       ├── bridge/                   # native.ts (JSBridge wrapper)
│       └── styles/                   # capsule-types.css
├── main/
│   ├── java/com/example/minddump/
│   │   └── web/
│   │       └── MindDumpWebBridge.kt  # @JavascriptInterface methods
│   └── assets/web/                   # npm build output
│       ├── index.html
│       ├── bundle.js
│       └── bundle.css
└── build.gradle.kts                  # + exec task for npm build
```

## Pages

### Home (`#/home`)

Component tree:
```
Home.svelte
├── SearchBar.svelte              # local filter, no JSBridge
├── CapsuleTypePicker.svelte      # RED/ORANGE/YELLOW/GREEN/BLUE filter
└── CapsuleList.svelte            # virtual scroll, day-grouped
    └── CapsuleCard.svelte ×N     # swipe-to-delete, todo progress bar
```

Data flow:
1. Mount → `Native.getCapsuleDates()` → store
2. Scroll to date → `Native.getCapsulesByDate(date)` → store
3. Type filter → reset dates, re-fetch
4. Search → local `.filter()`, no native call
5. Tap card → `#/editor/:id`
6. Swipe delete → `Native.deleteCapsule(id)` → store remove
7. FAB → `#/capture?source=home`
8. `Native.on('dataChanged')` → refresh visible dates
9. `Native.on('trigger')` → `#/capture?source=volume&traceId=xxx`

### Editor (`#/editor/:id`)

Component tree:
```
Editor.svelte
├── EditorToolbar.svelte          # back/type/attach/undo/redo/done
├── CapsuleTypePicker.svelte      # capsule type (color)
├── RichMarkdownField.svelte      # contenteditable WYSIWYG
├── TodoSection.svelte            # visible only for ORANGE type
│   └── TodoItem.svelte ×N        # checkbox/text edit/drag sort
└── AttachmentTray.svelte         # thumbnail grid + add/remove
```

Data flow:
1. Enter → `Native.getCapsule(id)` → editorStore
2. Text edit → serialize → debounce 2s → `Native.saveCapsule(json)`
3. Bold → `toggleBoldAroundSelection()` (ported from obsidian plugin)
4. Lists → `- ` / `1. ` auto-detect (ported from obsidian plugin)
5. Todo ops → `Native.addTodoItem()` / `toggleTodoItem()` / `deleteTodoItem()` / `reorderTodoItems()`
6. Media add → `Native.pickMedia()` → `Native.uploadMedia(file)` → update store → save
7. Type switch → update store → `Native.saveCapsule(json)`
8. Back → `#/home`

### Quick Capture (`#/capture?source=volume&traceId=xxx`)

Component tree:
```
Capture.svelte
├── QuickInputBar.svelte          # single-line quick input, auto-focus
├── CapsuleTypePicker.svelte      # quick type switch
└── AttachmentTray.svelte         # minimal attachment bar
```

Data flow:
1. Enter → auto-focus input
2. Submit → `Native.saveCapsule(json)` → toast → close/reset
3. New trigger → `Native.on('trigger')` → new traceId → clear input
4. Overlay Activity → close Activity
5. In-app → `#/home`

## JSBridge API

### Methods (all async via callback)

```
getCapsuleDates(filterJson?)
getCapsulesByDate(date, filterJson?)
getCapsule(id)
getArchivedCapsuleDates()
getArchivedCapsulesByDate(date)
saveCapsule(json) → {id}
deleteCapsule(id)
permanentlyDeleteCapsule(id)
restoreCapsule(id)
addTodoItem(capsuleId, text) → TodoItemJson
updateTodoItem(capsuleId, index, text)
toggleTodoItem(capsuleId, index)
deleteTodoItem(capsuleId, index)
reorderTodoItems(capsuleId, fromIndex, toIndex)
pickMedia() → MediaItemJson[]
uploadMedia(path, mimeType) → {uri}
deleteMedia(capsuleId, mediaIndex)
getAppSettings() → AppSettingsJson
```

### Events (native → web)

- `dataChanged` — sync/cleanup changed data; payload: `{reason}`
- `trigger` — volume key / tile / shortcut triggered; payload: `{source, traceId}`

### Data types

```
CapsuleJson: id, content (markdown), type (RED|ORANGE|YELLOW|GREEN|BLUE),
             tags[], source, attributionSource, todoItems[], mediaItems[],
             createdAt, updatedAt
TodoItemJson: text, completed, order
MediaItemJson: uri, mimeType, isVoice, fileName
AppSettingsJson: theme, defaultCapsuleType, markdownEnabled
```

### Android implementation

```kotlin
class MindDumpWebBridge(
    private val capsuleRepo: CapsuleRepository,
    private val settingsStore: TriggerSettingsStore,
    private val scope: CoroutineScope
) {
    @JavascriptInterface
    fun getCapsuleDates(filterJson: String, callback: JsCallback) {
        scope.launch { /* capsuleRepo.getDates(filter) → callback.onResult(json) */ }
    }
    // ... each method: launch in coroutine, serialize result, call callback
}
```

## Editor Port: obsidian-jot-plugin → Svelte

Source file: `obsidian-minddump-plugin/src/rich-markdown-field.ts` (~500 lines)

### Functions ported as-is (pure, no DOM API dependency)

- `serializeRootToMarkdown()` — DOM walk → markdown string
- `markdownToBlocks()` — markdown lines → DOM elements
- `parseInlineToFragment()` — inline `**bold**` → `<strong>`
- `normalizeMarkdownForSave()` — pre‑save string cleanup

### Functions ported with minor adaptation

- `setMarkdownIntoRoot()` — innerHTML manipulation (same in WebView)
- `toggleBoldAroundSelection()` — uses Selection API (standard in WebView)
- `getMarkdownCaretIndex()` / `setMarkdownCaretIndex()` — sentinel character offset tracking (standard DOM)
- `findBodyRangeForCaret()` — TreeWalker + text node analysis (standard DOM)

### Adaptation points

- `Obsidian.createFragment()` → `document.createDocumentFragment()`
- Module exports → Svelte `createEventDispatcher` / props
- `onChange` callback → Svelte `on:input` / `on:keyup`

### Not ported (self-implemented)

- **TodoSection.svelte** — independent component, HTML Drag and Drop for reorder, JSBridge for persistence
- **AttachmentTray.svelte** — thumbnail grid, native file picker via JSBridge
- **CapsuleTypePicker.svelte** — styled per existing `CapsuleUiTokens` / `CapsuleTypeVisuals`

## Build Integration

Gradle task in `app/build.gradle.kts`:

```kotlin
tasks.register<Exec>("buildWeb") {
    workingDir = file("src/web")
    commandLine("bash", "-c", "npm ci && npm run build")
    outputs.dir("src/main/assets/web")
}

tasks.named("preBuild") {
    dependsOn("buildWeb")
}
```

## What Stays Native

- Settings pages (`TriggerSettingsScreen`, `JotSyncSettingsScreen`, `SpeechRecognitionTestScreen`)
- Overlay Activities (`FlashNoteOverlayActivity`, `FlashCapsulePrototypeOverlayActivity`)
- Trigger system (VolumeKeyAccessibilityService, FallbackTileService, sidebar)
- Share ingress (`ShareIngressActivity`)
- Voice recognition (Sherpa ONNX)
- FNS sync orchestrator
- Reminder scheduling
- Notification management
