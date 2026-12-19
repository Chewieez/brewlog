# BrewLog Wear OS Companion & Cross-Watch Architecture

**Date:** 2026-12-13
**Size:** Project
**Status:** Approved

---

## Intent & Why

BrewLog currently runs on web (`apps/web`) and mobile (`apps/mobile`). At the pour-over station, checking a phone next to a scale pulls attention away from the kettle and requires tapping a wet-finger screen. A Wear OS watch app brings the brew timer directly to the wrist with tactile cues and ambient glanceability.

Critically, wrist placement varies: a left-handed barista wearing a watch on their left (pouring) hand cannot read the watch face mid-pour, whereas a right-handed barista wearing it on their left (non-pouring) hand can glance at it continuously. The watch app must serve both without locking into one posture:
1. **Eyes-free haptic grammar:** Distinct vibration signatures for countdown lead-ins, pour start, settle/drawdown transitions, and brew completion so a brewer can execute every stage purely by feel.
2. **High-contrast glanceable & Ambient UI:** Clear circular progress, tabular countdown, current/next stage name, and cumulative target water weight visible on an Always-On display between or during pours.
3. **Two entry points, one timer:** Works fully standalone on the watch with your synced saved recipes (custom + presets, with bundled presets as offline fallback) or Free Brew mode when the phone is across the room, and automatically notifies and mirrors active brews when started from `apps/mobile`.
4. **Apple Watch parity blueprint:** Establishes a shared JSON session/recipe contract in `@brewlog/core` and a platform-split `watchSync` interface in `apps/mobile` so the future `apps/watchos` (SwiftUI + `WatchConnectivity`) companion plugs in with matching features and UX.

---

## Goals

- Scaffold a native Kotlin + Jetpack Compose Wear OS application in `apps/wearos` using `applicationId "com.brewlog.app"` (matching `apps/mobile/app.json`).
- Support **Guided Recipe Timer** (using all saved custom recipes + presets synced from `apps/mobile` with bundled `preset_recipes.json` fallback when standalone, or the active scaled recipe pushed when phone-started) and **Free Brew Stopwatch** (elapsed timer with tap-to-split milestones).
- Implement a drift-free `BrewTimerForegroundService` with Wear `OngoingActivity` and `AmbientLifecycleObserver` Always-On Display support.
- Implement a `BrewHapticEngine` delivering distinct `VibrationEffect` patterns for `3-2-1` countdown lead-ins, stage start (pour/bloom), stage settle (agitation/drawdown/wait), and brew completion.
- Export platform-agnostic watch sync contract types (`WatchRecipePayload`, `WatchRecipeLibraryPayload`, `WatchSessionState`, `WatchCommandPayload`) from `@brewlog/core`, alongside an exported `preset_recipes.json` fallback asset (with an automated parity test against `DEFAULT_PRESET_RECIPES` and `DEFAULT_FREE_BREW_RECIPE`) for pre-sync / first-launch standalone use.
- Add an Expo Modules API local native module (`apps/mobile/modules/wear-datalayer`) wrapping Google Play Services Wearable DataLayer (`MessageClient`, `DataClient`, `CapabilityClient`) behind a platform-agnostic `watchSync` abstraction in `apps/mobile` (`watchSync.android.ts` + typed `watchSync.ios.ts` stub).
- Ensure starting a brew on `apps/mobile` triggers `apps/wearos` (posting a buzzing heads-up notification + `OngoingActivity` indicator for one-tap entry into the synced brew, or updating `ActiveBrewScreen` directly if already open), with two-way pause/resume/reset/split/finish sync for that phone-started session. Watch-started standalone brews remain local to the watch for v1.
- Log follow-up enhancement tickets / roadmap items for deferred v2 features.

---

## Non-Goals & Anti-Goals

### Deferred to Follow-Up Enhancement Tickets (Out of Scope for v1)
- **Wear OS Watch Tile & Watch Face Complications:** Quick-launch tile and ongoing complication surfaces.
- **Mirroring Watch-Started Brews onto `apps/mobile`:** Watch-started standalone brews stay local to `apps/wearos` in v1 rather than pushing onto `apps/mobile`.
- **Creating or Editing Recipes on the Watch:** Recipe CRUD stays on `apps/mobile` and `apps/web`; `apps/wearos` displays a read-only synced copy of your saved recipes and presets.
- **Post-Brew Stash Dose Deduction & Tasting Log Prompts:** Deducting coffee dose from `StashContext` or logging quick ratings/notes from the watch.
- **Implementing `apps/watchos`:** Only the shared `@brewlog/core` contract, `watchSync.ios.ts` stub, and parity mapping are part of this project; the SwiftUI watchOS app itself is a separate project.

### Anti-Goals
- Do not build `apps/wearos` in React Native or Expo: React Native lacks first-class Wear OS Ambient Mode, rotary crown scrolling, Wear Material 3 ergonomics, and lightweight foreground vibration services.
- Do not require Supabase login or Wi-Fi/internet access on the watch to run a standalone brew.
- Do not hand-edit `apps/mobile/android/` directly without encapsulating changes in `apps/mobile/modules/wear-datalayer/` and an Expo config plugin, because `apps/mobile/android/` is gitignored and regenerated by `npx expo prebuild`.
- Do not design UI that assumes the wearer can never look at their watch, or conversely assumes they are always looking at it.
- Zero emoji in code, comments, tests, UI copy, or documentation.

---

## Constraints

- **Package ID & Signing Match:** Google Play Services Wearable DataLayer requires the phone APK (`apps/mobile`) and Wear OS APK (`apps/wearos`) to share the exact `applicationId` (`com.brewlog.app`) and be signed with the same signing certificate (debug keystore in local dev, matching release keystore for distribution).
- **Android Build & Prebuild Compatibility:** `apps/mobile` runs Expo SDK 58 / React Native 0.88. All native Android DataLayer dependencies, `AndroidManifest.xml` declarations (`com.google.android.gms.wearable.BIND_LISTENER` service or runtime listeners, permissions), and Kotlin bridge code must live inside `apps/mobile/modules/wear-datalayer` so `expo prebuild --clean` preserves them.
- **Wear OS Platform Floor:** Target `minSdk = 30` (Wear OS 3.0+) so Jetpack Compose for Wear OS, Horologist, `AmbientLifecycleObserver`, `OngoingActivity`, and modern `VibrationEffect` APIs are available without legacy Wear 2 fallbacks.
- **Foreground Service & Background Wake Compliance:** Targeting Android 14+ / Wear OS 5+ (`targetSdk = 35`) requires declaring an explicit foreground service type (`specialUse` with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` for an active coffee brew timer) and handling `POST_NOTIFICATIONS` runtime permission gracefully (timer still runs in-process if denied). Because Wear OS 4/5 restricts background activity launches (`WearableListenerService` calling `startActivity()`), phone-initiated wakes use a buzzing heads-up notification + `OngoingActivity` rather than requesting `SYSTEM_ALERT_WINDOW` or `USE_FULL_SCREEN_INTENT` permissions.
- **Theme Alignment:** Follow BrewLog's **Tactile Dark Craft** palette (`canvas` `#0e0d0c`, pure `#000000` in OLED ambient mode, `panel` `#171513`, `accent` `#d97736`, `foreground` `#f5f0eb`, `foregroundSecondary` `#a8a29e`, `foregroundMuted` `#78716c`, `statusSuccess` `#22c55e`) with tabular monospace numerals for timers.

---

## Approaches Considered

1. **Approach 1 — Native Jetpack Compose Wear OS (`apps/wearos`) + Expo Local DataLayer Module (`apps/mobile/modules/wear-datalayer`) (Selected):**
   Standalone Kotlin/Jetpack Compose watch app sharing `com.brewlog.app` with `apps/mobile`, paired via an Expo Modules API Kotlin DataLayer module and abstracted behind `watchSync` in `apps/mobile` + shared JSON contract in `@brewlog/core`. Chosen because it satisfies both standalone offline brewing and instant phone-triggered watch wake/sync, preserves `expo prebuild` cleanliness, delivers native battery/Ambient/haptic behavior, and cleanly prepares the contract for future `apps/watchos`.
2. **Approach 2 — Same Architecture, Delivered in Two Separate Milestones (Standalone Watch First, Phone Bridge Second):**
   Build `apps/wearos` standalone first and defer the `apps/mobile` DataLayer bridge to a later milestone. Rejected as a combined target because "watch responds when starting from the phone" is a core v1 requirement, though implementation tasks can still execute sequentially (watch core first, then mobile bridge).
3. **Approach 3 — Supabase Realtime / LAN WebSocket Sync Instead of Wearable DataLayer (Dropped):**
   Avoids an Expo Kotlin module, but cannot wake a sleeping watch app reliably over Bluetooth, drains watch battery holding open sockets, requires network + auth on the watch, and contradicts the roadmap's Wearable DataLayer goal.

---

## Architecture & Deliverables

### 1. Shared Watch Contract & Preset Export (`packages/core`)

Create `packages/core/src/watchContract.ts` (re-exported from `packages/core/src/index.ts`):
- **`WATCH_CONTRACT_VERSION = 1`**
- **`WatchBrewMode`:** `'recipe' | 'free_brew'`
- **`WatchCommandOrigin`:** `'phone' | 'watch'`
- **`WatchRecipePayload`:** Minimal self-contained recipe snapshot needed by any watch client:
  - `id: string`
  - `name: string`
  - `brewMethod: BrewMethodType`
  - `coffeeDoseGrams: number`
  - `waterAmountGrams: number`
  - `ratio: number`
  - `grindSize: string`
  - `waterTempCelsius: number`
  - `totalTimeSeconds: number`
  - `isPreset?: boolean`
  - `isFavorite?: boolean`
  - `stages: BrewStage[]`
- **`WatchRecipeLibraryPayload`:** Passive library snapshot replicated to the watch for standalone browsing:
  - `schemaVersion: 1`
  - `updatedAtEpochMs: number`
  - `recipes: WatchRecipePayload[]` (saved custom recipes followed by presets, matching `RecipeContext` ordering)
  - `weightUnit: WeightUnit` (`'metric' | 'imperial'`)
  - `temperatureUnit: TemperatureUnit` (`'celsius' | 'fahrenheit'`)
- **`WatchSplitPayload`:** Mirrors `BrewSplit` (`id`, `second`, `intervalSeconds`, `label`, `tag`, `waterWeightGrams`).
- **`WatchSessionState`:** Canonical synced session payload:
  - `schemaVersion: 1`
  - `sessionId: string` (UUID generated when a brew session starts or recipe changes)
  - `origin: WatchCommandOrigin`
  - `updatedAtEpochMs: number`
  - `mode: WatchBrewMode`
  - `isRunning: boolean`
  - `isFinished: boolean`
  - `elapsedMs: number` (computed at `updatedAtEpochMs` so the receiving device extrapolates drift-free elapsed time from `updatedAtEpochMs` when `isRunning == true`)
  - `recipe: WatchRecipePayload`
  - `splits: WatchSplitPayload[]`
  - `weightUnit: WeightUnit` (`'metric' | 'imperial'`)
  - `temperatureUnit: TemperatureUnit` (`'celsius' | 'fahrenheit'`)
- **`WatchTimerAction`:** `'start' | 'pause' | 'reset' | 'finish' | 'sync_state' | 'record_split'`
- **`WatchCommandPayload`:** `{ schemaVersion: 1; action: WatchTimerAction; session: WatchSessionState }`

**Single-Source Preset Asset Generation:**
- Add a Node script (e.g., `packages/core/scripts/export-watch-presets.mjs` wired to an npm script `export:watch-presets`) that serializes `DEFAULT_PRESET_RECIPES` and `DEFAULT_FREE_BREW_RECIPE` into `apps/wearos/app/src/main/assets/preset_recipes.json` using the `WatchRecipePayload` shape (with deterministic `createdAt`-free output so diffs stay clean).
- Add a Vitest test in `packages/core` verifying `apps/wearos/app/src/main/assets/preset_recipes.json` stays in sync with `DEFAULT_PRESET_RECIPES`.

---

### 2. Mobile Watch Sync Layer & Expo Native Module (`apps/mobile`)

#### A. Local Expo Module (`apps/mobile/modules/wear-datalayer/`)
- `expo-module.config.json` + `android/build.gradle` depending on `com.google.android.gms:play-services-wearable` and `org.jetbrains.kotlinx:kotlinx-coroutines-play-services`.
- `WearDataLayerModule.kt` (Expo Modules API `Module`):
  - `isWatchAvailableAsync(): Promise<boolean>` via `CapabilityClient` (`"brewlog_wear_app"` capability) / `NodeClient.connectedNodes`.
  - `syncRecipeLibraryAsync(jsonPayload: String): Promise<boolean>` — writes a persistent `DataClient` item at `/brewlog/recipes` containing `WatchRecipeLibraryPayload` so Wearable DataLayer replicates all saved custom recipes, presets, and display units silently whenever the watch is paired/reconnected.
  - `sendSessionCommandAsync(jsonPayload: String): Promise<boolean>` — broadcasts `MessageClient.sendMessage(nodeId, "/brewlog/command", bytes)` to all connected nodes with `"brewlog_wear_app"` capability AND updates `DataClient` item at `/brewlog/active_session` so a temporarily sleeping/reconnecting watch still picks up active state.
  - Emits Expo module event `"onWatchCommand"` whenever `WearableListenerService` (or an active `MessageClient.OnMessageReceivedListener`) receives `/brewlog/command` from the watch.
- Config plugin (`app.plugin.js` or module's `AndroidManifest.xml` merge) ensuring `WearableListenerService` with `BIND_LISTENER` for `/brewlog/*` is merged into `apps/mobile/android` across `expo prebuild` runs.
- Register the local module via `apps/mobile/package.json` / Expo autolinking (Expo autolinks local modules under `apps/mobile/modules/*` automatically in SDK 58; verify during prebuild).

#### B. Platform-Split Watch Bridge (`apps/mobile/src/lib/watchSync/`)
- `types.ts`: `WatchSyncAdapter` interface (`isAvailable()`, `syncRecipeLibrary(library: WatchRecipeLibraryPayload)`, `pushCommand(command: WatchCommandPayload)`, `subscribe(listener)`).
- `watchSync.android.ts`: Wraps `wear-datalayer` native module, safely no-oping if running in Expo Go without the native module compiled.
- `watchSync.ios.ts`: No-op implementation returning `isAvailable() => Promise.resolve(false)` with typed `WatchSyncAdapter` parity, ready to bind to a future `watch-connectivity` Expo module for `apps/watchos`.
- `index.ts`: Re-exports platform-resolved `watchSync`.

#### C. `RecipeContext`, `SettingsContext`, `useMobileBrewTimer` & `TimerScreen` Integration
- **Passive Recipe & Unit Library Sync:** Whenever `recipes` (`[...customRecipes, ...DEFAULT_PRESET_RECIPES]`) in `RecipeContext` or `settings.weightUnit` / `settings.temperatureUnit` in `SettingsContext` updates (after initial hydration), push a `WatchRecipeLibraryPayload` via `watchSync.syncRecipeLibrary(...)` to `/brewlog/recipes`. This is a silent background `DataClient` update and never wakes or notifies the watch.
- Keep `useMobileBrewTimer` scoped to `TimerScreen` (`apps/mobile/app/(tabs)/index.tsx`) for v1 since watch-started standalone brews do not hijack or hydrate `apps/mobile`.
- **Phone-to-Watch Trigger Scope:** Idle recipe browsing, mode switching, or dose/water scaling on `apps/mobile` does **not** wake or emit commands to the watch. Sync begins when the user presses **Start** (`origin: 'phone'`), generating a `sessionId` and pushing `action: 'start'` with the active scaled `WatchRecipePayload` (supporting both presets and custom recipes).
- While a phone-started session is active (`activeSyncedSessionId`), `pause`, `start` (resume), `reset`, `recordSplit`, and `finish` (`handleFinishBrew` in Free Brew) emit corresponding `WatchCommandPayload` updates (`origin: 'phone'`).
- Subscribe to incoming `WatchCommandPayload` events (`origin: 'watch'`):
  - Ignore events if `payload.session.sessionId !== activeSyncedSessionId` or `payload.session.updatedAtEpochMs <= lastAppliedTimestamp` (ensuring standalone watch brews never overwrite phone state and stale packets are ignored).
  - Apply incoming `pause`, `start` (resume), `reset`, `record_split`, and `finish` (setting `isFreeBrewFinished = true` in Free Brew) without re-emitting an echo back to the watch (`applyRemoteSync` path).
- Unit conversions: pass `settings.weightUnit` (`'g' | 'oz'`) and `settings.temperatureUnit` (`'C' | 'F'`) in `WatchSessionState` so the watch formats water targets and temperatures matching the user's phone settings.

---

### 3. Wear OS Application (`apps/wearos`)

#### A. Project Layout & Tooling
- Independent Gradle build in `apps/wearos/` (`settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `app/build.gradle.kts`).
- `namespace = "com.brewlog.app"`, `applicationId = "com.brewlog.app"`, `minSdk = 30`, `targetSdk = 35` (or current Wear OS SDK), `compileSdk = 35`.
- Required Wear capability declaration in `app/src/main/res/values/wear.xml`:
  `<string-array name="android_wear_capabilities"><item>brewlog_wear_app</item></string-array>`
- Uses Jetpack Compose for Wear OS (`androidx.wear.compose:compose-material3` / `compose-foundation` / `compose-navigation`), `com.google.android.horologist:horologist-compose-layout`, `androidx.wear:wear-ongoing`, `androidx.wear:wear-tooling-preview`, `kotlinx-serialization-json`, and `com.google.android.gms:play-services-wearable`.
- Shares the debug signing configuration strategy with `apps/mobile/android/app/debug.keystore` for local emulator/device pairing (referenced or copied via Gradle config with clear README instructions so developers don't hit signature-mismatch silent DataLayer failures).

#### B. Core Timer & Service Layer
- **`BrewTimerEngine` (pure Kotlin state machine, unit-tested on JVM):**
  - Drift-free elapsed calculation using `SystemClock.elapsedRealtime()` (injected clock interface for deterministic JVM tests).
  - Evaluates current stage, next stage, stage progress (`0f..1f`), total progress (`0f..1f`), remaining seconds, and `3-2-1` countdown triggers.
  - Supports both `RECIPE` mode (auto-completes at `totalTimeSeconds` unless `totalTimeSeconds == 0`) and `FREE_BREW` mode (counts up indefinitely, records `WatchSplitPayload` entries with `intervalSeconds`).
  - Applies incoming remote `WatchCommandPayload` (`origin == "phone"`) by extrapolating `elapsedMs + max(0, nowEpochMs - updatedAtEpochMs)` when `isRunning == true`, and suppresses echo emissions when applying remote state.
- **`BrewTimerForegroundService`:**
  - Keeps timer running reliably when the wrist sleeps or screen turns off.
  - Publishes an `OngoingActivity` notification so a tap on the watch face's ongoing brew indicator brings the user straight back to `ActiveBrewScreen`.
  - Requests `POST_NOTIFICATIONS` on Android 13+ (Wear OS 4+) prior to or at first brew start, degrading gracefully to an in-process service timer if denied.
- **`BrewHapticEngine`:**
  - Interfaces with `VibratorManager` / `Vibrator` (abstracted behind a `HapticPerformer` interface for unit testing event emission).
  - Distinct waveform signatures (with fallback for vibrators without amplitude control):
    - `COUNTDOWN_TICK` (3s, 2s, 1s before upcoming stage): single crisp `35ms` pulse.
    - `STAGE_POUR_START` (stage types `bloom`, `pour`): double-tap cadence `[0, 90, 70, 140]` — distinct "pick up kettle / pour" signal.
    - `STAGE_SETTLE` (stage types `agitation`, `drawdown`, `wait`, `press`, `other`): single firm hold `[0, 170]` — distinct "stop pouring / agitate / wait" signal.
    - `BREW_COMPLETE`: triple cadence `[0, 100, 70, 100, 70, 230]`.
    - `TAP`: short `20ms` click.
  - Includes a toggleable `hapticsEnabled` preference (default `true`) accessible in secondary timer controls.
- **`RecipeRepository` (Watch Local Storage + Bundled Fallback):**
  - On first launch before any phone sync, loads bundled `preset_recipes.json` from assets (`DEFAULT_PRESET_RECIPES`).
  - Persists synced `WatchRecipeLibraryPayload` (`recipes`, `weightUnit`, `temperatureUnit`) from DataClient `/brewlog/recipes` into app-private storage (`filesDir/synced_recipes.json` via atomic write) and exposes a `StateFlow` so `HomeScreen` stays up to date offline even when the phone is out of range.
- **`WearDataLayerService` (`WearableListenerService`):**
  - Listens for `/brewlog/recipes` data items (`onDataChanged`) to silently update `RecipeRepository` without buzzing or waking the screen (also checks `DataClient.getDataItems()` on app launch in case updates arrived while disconnected).
  - Listens for `/brewlog/command` messages and `/brewlog/active_session` data items from `apps/mobile`.
  - On receiving `action == "start"` (`origin == "phone"`):
    - *(Builder/Architect call)* If the watch currently has no active standalone brew (`idle` or `finished`), load the incoming `WatchRecipePayload` and `sessionId` into `BrewTimerEngine`, start `BrewTimerForegroundService`, trigger a distinct phone-sync alert vibration, and post a high-priority heads-up notification + `OngoingActivity` indicator (tapping opens `ActiveBrewScreen`). If `MainActivity` is already foregrounded, navigate/update directly to `ActiveBrewScreen` without requiring `SYSTEM_ALERT_WINDOW` or `USE_FULL_SCREEN_INTENT`.
    - *(Builder/Architect call)* If the watch already has an active or paused standalone brew in progress (`origin == "watch"` and `!isFinished`), do not silently clobber it; instead, post a notification offering a `"Switch to Phone Brew"` action that replaces the local session if tapped.
  - Only when the active watch session is phone-initiated (`session.origin == "phone"` — tracked via `isPhoneLinkedSession`), pausing, resuming, resetting, recording a split, or finishing mid-brew on the watch sends `/brewlog/command` (`origin: "watch"`) back to the connected phone node. Watch-started standalone brews (`isPhoneLinkedSession == false`) stay local to the watch.

#### C. Wear OS Screens & UX (`SwipeDismissableNavHost`)
1. **Home / Launcher Screen (`HomeScreen`):**
   - Rotary-scrollable `ScalingLazyColumn` (`#0e0d0c` canvas).
   - If a brew is currently active/paused, an accented `"Active Brew"` resume pill pins at the top.
   - `"Free Brew"` stopwatch launcher chip (copper accent highlight).
   - Synced `"Saved Recipes"` section (user-created custom recipes synced from `apps/mobile`, omitted if none exist yet) followed by `"Presets"` (synced presets or bundled fallback), showing recipe name, brew method label, total time (`3:30`), and dose/water summary (`30g / 500g` or localized `oz` from synced settings).
2. **Pre-Brew Overview Screen (`PreBrewScreen`):**
   - Rotary-scrollable `ScalingLazyColumn` split cleanly for round viewports (`192dp–227dp`):
     - **Above the fold:** Brew method + total time (`V60 • 3:30`), recipe name (max 2 lines), core `dose -> target water` readout (`30g -> 500g`), and the primary copper `"Start Brew"` button (large touch target).
     - **Below the fold:** Compact prep specs (`Ratio`, `Temp`, `Grind`, `Stage count`) followed by the scrollable stage-by-stage preview (`start time • name • target weight`).
3. **Active Brew Screen (`ActiveBrewScreen`):**
   - **Active Display (`Recipe` mode):**
     - Outer circular progress ring (`#d97736` copper arc over `#171513` track) showing current stage progress (with thin inner/secondary or segment ticks for total progress).
     - Top caption: stage index + name (e.g., `2/5 • Main Pour Phase 1`).
     - Center hero: large tabular monospace timer (`01:15` counting down or elapsed — default stage remaining / total elapsed clearly labeled) and target cumulative water weight (`-> 300g` in `#f5f0eb`).
     - Sub-line: `Next: Main Pour 2` or stage instruction snippet.
     - Bottom primary controls: single prominent Pause/Resume button (large tap target), with Reset and Haptics toggle on a swipe-down / page-2 drawer (`HorizontalPager` or scrollable below) to prevent accidental mid-brew resets.
   - **Active Display (`Free Brew` mode):**
     - Large tabular elapsed stopwatch (`02:14`).
     - Primary `"Split"` button + `"Pause/Resume"` button; secondary drawer/scroll controls below the fold include `"Finish"` (emits `'finish'` and navigates to `BrewCompleteScreen`), `"Reset"`, `"Haptics"` toggle, and the scrollable split list showing split `#`, total time, and `+delta`.
   - **Ambient / Always-On Display (`AmbientLifecycleObserver`):**
     - Switches canvas to `#000000` pure OLED black, disables animations/fills, renders thin monochrome/muted-copper progress arc + large tabular time + current stage name + target weight (`-> 300g`), updating on ambient ticks so both left-wrist and right-wrist wearers can read status without waking the screen.
4. **Brew Complete Screen (`BrewCompleteScreen`):**
   - Displays `"Brew Complete"`, total elapsed time, recipe name (or split count in Free Brew), and `"Done"` / `"Brew Again"` actions.
   - *(Builder/Architect call)* Tapping `"Done"` clears only the watch state and returns to `HomeScreen` without sending `reset` to `apps/mobile`, so post-brew actions on the phone (`Deduct Dose`, `Save as Custom Recipe`, `Add Review`) remain intact. Tapping `"Brew Again"` starts a fresh local session (and if phone-linked, sends a new `reset`/`start` or starts standalone—cleanest is starting a fresh standalone watch brew or re-running the recipe locally).

---

### 4. Apple Watch (`apps/watchos`) Parity Plan

To guarantee future `apps/watchos` parity without rework:
- **Shared Schema:** `WatchRecipePayload`, `WatchRecipeLibraryPayload`, `WatchSessionState`, and `WatchCommandPayload` use standard JSON primitives (`string`, `number`, `boolean`, arrays) with explicit `schemaVersion`, directly decodable via Swift `Codable` alongside Kotlin `kotlinx.serialization`.
- **Shared Presets:** The same preset export script pattern can emit `preset_recipes.json` into `apps/watchos` resources at build time.
- **Unified Mobile Hookup:** `useMobileBrewTimer` and `RecipeContext` call `watchSync` without any Wear OS-specific concepts. Adding `apps/watchos` later only requires implementing `watchSync.ios.ts` over `WatchConnectivity` (`WCSession.updateApplicationContext` for `syncRecipeLibrary`, `WCSession.sendMessage` / `transferUserInfo` for `pushCommand`) and mapping the 4 haptic signatures (`COUNTDOWN_TICK`, `STAGE_POUR_START`, `STAGE_SETTLE`, `BREW_COMPLETE`) to `WKInterfaceDevice.current().play(...)` inside a `WKExtendedRuntimeSession`.

---

## Verification Strategy

- **`@brewlog/core` (Vitest):**
  - Validate `WatchRecipeLibraryPayload`, `WatchCommandPayload`, and `WatchSessionState` serialization and round-trip helpers.
  - Verify `apps/wearos/app/src/main/assets/preset_recipes.json` matches `DEFAULT_PRESET_RECIPES` and `DEFAULT_FREE_BREW_RECIPE`.
- **`apps/mobile` (Vitest + TypeScript):**
  - Unit tests for `watchSync` payload construction, `RecipeContext` / `SettingsContext` library sync emission, echo suppression (`origin` + `updatedAtEpochMs`), and `useMobileBrewTimer` command emission/remote application.
  - `npm run typecheck` across all workspaces.
- **`apps/wearos` (Gradle JVM Unit Tests + Wear Compose UI Tests):**
  - `BrewTimerEngineTest`: drift-free timing, stage transitions, `3-2-1` countdown triggers, Free Brew splits, remote state extrapolation, and echo prevention.
  - `RecipeRepositoryTest`: deserializing bundled `preset_recipes.json` fallback, atomic persistence of synced `WatchRecipeLibraryPayload`, and unit preference updates.
  - `BrewHapticEngineTest`: verifying exact cue sequence emitted for bloom/pour vs. settle/drawdown vs. completion.
  - Compose UI tests (`createComposeRule` / Robolectric or Wear screenshot tests) verifying round-screen layouts (`192dp` and `227dp` round viewports) have no clipped text and accessible controls.
- **Device / Emulator Integration Checklist:**
  - Standalone Wear OS emulator test: Guided preset/synced-recipe brew + Free Brew splits + Ambient mode transition + Ongoing Activity return.
  - Paired Android emulator + Wear OS emulator (`adb -s <phone> forward tcp:5601 tcp:5601`): Custom recipes created on `apps/mobile` appear under `Saved Recipes` on `apps/wearos`; Start/Pause/Reset on `apps/mobile` notifies and syncs `apps/wearos`, and watch pause/resume updates `apps/mobile`.

---

## Open Decisions & What's Left to the Builder

- **Builder's Call:**
  - Exact Gradle version catalog (`gradle/libs.versions.toml`) library versions compatible with `compileSdk = 35` and `minSdk = 30`.
  - Exact `OngoingActivity` status icon vector asset and launcher icon assets under `apps/wearos/app/src/main/res/`.
  - Whether `ActiveBrewScreen` places Reset/Haptics on a vertical scroll section below the fold or a second `HorizontalPager` page (choose whichever causes fewer accidental gestures alongside Wear's swipe-to-dismiss).
  - Exact `adb` / gradle helper scripts in root `package.json` (e.g., `dev:wearos`, `test:wearos`) if helpful.
- **Repo Documentation Updates (per `AGENTS.md` before final PR):**
  - Create enhancement GitHub issues / `docs/ROADMAP.md` backlog items for Watch Tile & Complications, Mirroring Watch-Started Brews, and Post-Brew Stash Deduction.
  - Update `README.md`, `docs/ROADMAP.md`, and add `docs/devlogs/YYYY-MM-DD-wearos-companion.md` when implementation completes.
