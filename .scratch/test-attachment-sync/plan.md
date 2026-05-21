# Attachment Sync Test Plan

## 1. Overview

Test image attachment upload, download, and sync interaction with note files (MD/jot) through the real FNS server.

### Architecture

```
App Capsule (with media refs)
    │
    ├── FnsPushProcessor
    │       └── pushOutboundAttachments()
    │               ├── FileUploadCheck │ handshake
    │               ├── FileUpload    │ binary chunks (512KB each)
    │               └── FileUploadAck │ server confirms
    │
    ├── FnsPullProcessor
    │       └── enqueueJotAttachmentPulls()
    │               ├── FileChunkDownload │ request
    │               └── binary chunks    │ server sends data
    │
    └── CapsuleMediaManager
        ├── insertPlaceholderMedia()
        ├── updateMediaAfterDownload()
        └── listAttachmentFilesForFnsSync()
```

### Bridge APIs for testing

| Method | Usage |
|--------|-------|
| `__mdBridge.saveCapsule(json)` | Create capsule with content referencing images |
| `__mdBridge.addMedia(capsuleId, uri, mimeType)` | Add attachment to existing capsule |
| `__mdBridge.removeMedia(mediaId)` | Remove attachment |
| `__mdBridge.pickMedia()` | Get media from gallery |
| `__mdBridge.updateSettings(json)` | Configure FNS sync |
| `__mdBridge.triggerSync()` | Trigger push/pull sync |
| `__mdBridge.getSettings()` | Read current settings |

## 2. Test Scenarios

| # | Scenario | Type | Priority |
|---|----------|------|----------|
| A1 | Create capsule with image → sync → verify upload | Push | P0 |
| A2 | Server has capsule with image → pull → verify download | Pull | P0 |
| A3 | Delete attachment → sync → verify deletion | Push delete | P1 |
| A4 | Multiple attachments per capsule → sync | Push | P1 |
| A5 | Attachment reference in note content → sync → verify both synced | Combined | P1 |
| A6 | Update capsule with new attachment → sync | Push update | P2 |
| A7 | Large image > 512KB (chunked upload) → sync | Push | P2 |
| A8 | Pull attachment that already exists locally → skip | Pull idleempotent | P2 |

## 3. Execution Plan

### Phase 1: Attachment test utility (`AttachmentTestUtil.kt`)
- Create a helper class with:
  - `createSampleImage(width, height): ByteArray` — generates PNG bytes in-memory
  - `injectAttachmentViaBridge(capsuleId, imageBytes, mimeType)` — calls `__mdBridge.addMedia()` 
  - `createCapsuleWithAttachment(content, imageBytes)` — full flow: create capsule + add media
  - `verifyAttachmentOnDisk(relativePath)` — checks if file exists in app's filesDir

### Phase 2: Push attachment tests (`AttachmentPushTest.kt`)
- Test A1: Create capsule + add image → triggerSync → poll 25s for no error
- Test A3: Attachment delete → triggerSync → poll no error
- Test A4: 3 attachments per capsule → sync → poll no error

### Phase 3: Pull attachment tests (`AttachmentPullTest.kt`)
- Test A2: pull sync → verify capsule list shows capsule with attachment
- Test A8: pull same data twice → second pull is no-op

### Phase 4: Combined MD+attachment tests (`NoteAttachmentSyncTest.kt`)
- Test A5: Create note referencing image → sync → verify interaction

## 4. Key Design Decisions

- Use `Espresso.onView(WebView) + evaluateJavascript(callback)` pattern (proven in existing tests)
- Use polling-based error detection (1s intervals, 25s timeout) — matches `RemoteSyncPushTest`
- Image generation: in-memory PNG via `android.graphics.Bitmap` + `Bitmap.compress`
- Settings persistence: `__mdBridge.updateSettings()` with `fnsAutoSyncOnHomeOpen=false`
- Attachment verification: check `CapsuleMediaManager.getMediaByRemotePath()` or data-testid in WebView

## 5. Test Infrastructure Needed

| File | Purpose |
|------|---------|
| `AttachmentTestUtil.kt` | Test utility for image generation and bridge interaction |
| `AttachmentPushTest.kt` | Push-side attachment CRUD + sync |
| `AttachmentPullTest.kt` | Pull-side attachment download verification |
| `NoteAttachmentSyncTest.kt` | Combined note + attachment interaction |

## 6. Existing patterns to follow

- `RemoteSyncPushTest.kt` — push CRUD with polling error detection
- `SyncFlowTest.kt` — basic bridge interaction (evaluateJavascript ViewAction)
- `jsEscape(s)` — string escaping for JS bridge calls
- `waitForSyncWithPolling()` / `isErrorToastVisible()` — polling pattern
