# MindDump

## Architecture
- Three-module: `:core` (data/sync/voice), `:service` (A11y/overlay), `:app` (WebView SPA)
- Hilt DI across all modules
- Svelte SPA in WebView for all UI except overlay/sidebar (native)
- FNS sync via WebSocket (foreground only)
- Sherpa-ONNX offline voice recognition
- jj (Jujutsu) for version control

## Modules
- `:core` — Room DB, repositories, FNS sync engine, Sherpa voice, settings store, trigger system
- `:service` — VolumeKeyA11yService, capsule overlay, smart sidebar, notifications, reminders, boot recovery
- `:app` — MainActivity, WebView, JSBridge, ShareIngress, Svelte SPA (Home/Editor/Capture/Settings)

## Build
```bash
# Build the SPA first (required before Android build)
cd app/src/web && npm ci && npm run build

# Build Android
./gradlew assembleDebug

# Build specific module
./gradlew :core:assembleDebug
./gradlew :service:assembleDebug
./gradlew :app:assembleDebug
```

## Web SPA
- **Framework:** Svelte 4 (`^4.2.0`), single-page app, no SvelteKit
- **Build:** Vite 5 + `@sveltejs/vite-plugin-svelte`, output to `app/src/main/assets/web/` (single `bundle.js` + `bundle.css`)
- **Languages:** TypeScript (bundler moduleResolution), PostCSS
- **Styling:** Tailwind CSS 3 + `tailwindcss-animate` + `@tailwindcss/typography`, dark mode via `class`, custom HSL CSS variable theme with brand colors (`md-red`, `md-orange` etc.)
- **Icons:** lucide-svelte (`^1.0.1`)
- **Utilities:** clsx + tailwind-merge (`cn()` in `src/lib/utils.ts`)
- **State:** Svelte stores (`src/stores/`)
- **Routing:** Manual component-based routing (`src/routes/Home.svelte`, `Editor.svelte`), no router library
- **JSBridge:** `src/bridge/native.ts` — wraps `window.__mdBridge` (Android `addJavascriptInterface`) as `Native.xxx()` promises
- **No external UI library** (no shadcn-svelte, no TanStack, no Superforms)

## JSBridge
- Native bridge injected as `window.__mdBridge` via `addJavascriptInterface`
- SPA wrapper: `app/src/web/src/bridge/native.ts` exposes `Native.xxx()` promises
- Settings channel: `Native.getSettings()` / `Native.updateSettings(json)`
- Voice channel: `Native.startVoiceCapture()` / `Native.stopVoiceCapture()`
- Events from native: `Native.on('navigate', cb)`, `Native.on('dataChanged', cb)`, `Native.on('voicePartial', cb)`, `Native.on('voiceLevel', cb)`

## Key Patterns
- Overlay/sidebar are native (TYPE_ACCESSIBILITY_OVERLAY) for instant response
- FNS sync connects WebSocket only during syncNow(), no persistent presence
- Settings stored in Room, exposed via JSON channel to WebView
- Voice uses Sherpa-ONNX offline SenseVoice model (no network dependency)
- All UI strings in SPA are currently inline Chinese text

## Version Control
- Managed with jj (Jujutsu), not git
- Commit messages in Chinese
- Working copy is auto-created by jj after operations
