# Swipe Delete & Recycle Bin - Design Spec

## Overview
Add right-swipe gesture on home page capsule cards to reveal a delete button. Deleting a capsule moves it to the recycle bin (soft delete). A dedicated recycle bin page allows restore, permanent delete, and clear all.

## Current Infrastructure (Already Exists)
- `Native.deleteCapsule(id)` — soft-deletes capsule (sets `deletedAt`)
- `Native.restoreCapsule(id)` — restores from archive
- `Native.permanentlyDeleteCapsule(id)` — hard deletes
- `Native.getArchivedCapsuleDates()` — returns dates with archived items
- `Native.getArchivedCapsulesByDate(date)` — returns archived capsules for a date
- `CapsuleRepository.softDeleteById`, `restoreById`, `deleteHardById`
- Hash-based SPA routing in `main.ts`

## What Needs to Be Built

### 1. Swipe-to-Reveal Delete on CapsuleCard (Home page)
- **Gesture**: Touch-based right-swipe on `CapsuleCard.svelte`. Card translates right, revealing a red delete button area (80px wide) on the left.
- **Snap behavior**: Swipe less than 50% of reveal width → snap back. Swipe >= 50% → snap open fully (show delete button). Swiping left (back) at any point snaps closed.
- **Delete button**: Red background, trash icon, Chinese text "删除". Covers the revealed area.
- **Delete action**: Click button → `Native.deleteCapsule(id)` → card slides left + fades out (300ms) → removed from DOM via store update.
- **Edge cases**: Disable swipe during animation; only one card can be swiped open at a time (close others).

### 2. Store Updates (`capsuleStore.ts`)
- Add `removeCapsuleFromGroups(id: string)` to `capsuleStore` — removes capsule from date groups after delete animation.
- Add `loadArchivedDates()` — fetches archived capsule dates/groups via `Native.getArchivedCapsuleDates()` / `getArchivedCapsulesByDate()`.
- Export `archivedDateGroups` writable store for the recycle bin page.

### 3. Recycle Bin Page (`/recycle`)
- New component `app/src/web/src/routes/RecycleBin.svelte`.
- Renders archived capsules in date groups (same layout as Home, but each capsule card shows two action buttons instead of swipe):
  - **Restore** button → `Native.restoreCapsule(id)` → card removed from list with fade-out.
  - **Delete permanently** button → `Native.permanentlyDeleteCapsule(id)` → card removed with fade-out.
- Top: title "回收站", back button `< 返回".
- Bottom: "清空回收站" button → shows confirmation dialog → calls `Native.permanentlyDeleteAllArchived()` → clears list.
- Empty state: "回收站为空" with a back link.

### 4. Native Bridge Addition
- Add `permanentlyDeleteAllArchived()` to `MindDumpWebBridge.kt`:
  ```kotlin
  @JavascriptInterface
  fun permanentlyDeleteAllArchived(): String {
      runBlocking { capsuleRepository.deleteHardAllArchived() }
      return "{}"
  }
  ```
- Add `deleteHardAllArchived()` to `CapsuleRepository.kt` → iterates `observeDeletedDesc().first()` and hard-deletes each.

### 5. Routing (`main.ts`)
- Add route `/recycle` → mounts `RecycleBin` component.
- Home page: add small "回收站" entry link (e.g., in the empty state or as a footer link).

### 6. Navigation Entry
- Home page: add a "回收站" text link at the bottom of the capsule list area (or in the header area) so users can navigate to the recycle bin.

## Files Changed

| File | Change |
|------|--------|
| `app/src/web/src/components/CapsuleCard.svelte` | Add touch swipe gesture, delete button, delete animation |
| `app/src/web/src/components/CapsuleList.svelte` | Add swipe state management (close others), pass delete handler |
| `app/src/web/src/stores/capsuleStore.ts` | Add `removeCapsuleFromGroups`, `loadArchivedDates`, `archivedDateGroups` |
| `app/src/web/src/stores/capsuleStore.ts` | Export `Native.deleteCapsule` via store method |
| `app/src/web/src/routes/RecycleBin.svelte` | New recycle bin page |
| `app/src/web/src/routes/Home.svelte` | Add recycle bin entry link |
| `app/src/web/src/main.ts` | Add `/recycle` route |
| `app/src/web/src/bridge/native.ts` | Add `permanentlyDeleteAllArchived()` typed method |
| `core/.../CapsuleRepository.kt` | Add `deleteHardAllArchived()` |
| `app/.../MindDumpWebBridge.kt` | Add `permanentlyDeleteAllArchived()` bridge method |

## Edge Cases
- Rapid successive swipes: only process one at a time.
- Tap while swiped open: should close (snap back) instead of navigating to editor.
- Delete from empty recycle bin: no-op, button disabled.
- Restore all and then clear: ensure store reflects state correctly.
- Screen rotation / Activity re-creation: state reset, data re-fetched from native.
