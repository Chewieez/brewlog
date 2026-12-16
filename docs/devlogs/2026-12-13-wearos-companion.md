# Devlog: Wear OS Companion App & Cross-Watch Sync Contract

**Date:** 2026-12-13
**Design Spec:** [`docs/superpowers/specs/2026-12-13-wearos-companion-design.md`](../superpowers/specs/2026-12-13-wearos-companion-design.md)
**Implementation Plan:** [`docs/superpowers/plans/2026-12-13-wearos-companion.md`](../superpowers/plans/2026-12-13-wearos-companion.md)

## Executive Summary
Delivered the standalone-capable, phone-synced native Kotlin and Jetpack Compose Wear OS companion (`apps/wearos`), backed by a versioned JSON contract and preset asset exporter in `@brewlog/core` and a local Expo Modules API Wearable DataLayer bridge (`apps/mobile/modules/wear-datalayer`) behind `watchSync` (`watchSync.android.ts` + `watchSync.ios.ts` parity stub).

## Problem Statement
Pour-over brewing next to a scale pulls focus away from the kettle and forces wet-finger interaction with a phone screen. Wrist placement also varies by handedness: a right-handed brewer wearing a watch on their non-pouring wrist can glance at an Ambient dial continuously, while a left-handed brewer pouring with their watch hand relies on unmistakable haptic cues. The watch app needed to run standalone offline (with synced custom recipes and bundled presets), respond automatically when a brew starts on `apps/mobile`, and establish a clean shared schema for future `apps/watchos` parity.

## Architecture & Cross-Package Deliverables
- **Shared Watch Contract & Preset Asset Exporter (`packages/core`):**
  - Added `packages/core/src/watchContract.ts` (re-exported via `packages/core/src/index.ts`) defining `WATCH_CONTRACT_VERSION = 1`, `WatchRecipePayload`, `WatchRecipeLibraryPayload`, `WatchSplitPayload`, `WatchSessionState`, `WatchCommandPayload`, `toWatchRecipePayload`, `buildWatchRecipeLibraryPayload`, `buildWatchCommandPayload`, `parseWatchCommandPayload`, and `parseWatchRecipeLibraryPayload`.
  - Added `packages/core/scripts/export-watch-presets.mjs` (wired to root `npm run export:watch-presets`) to deterministically serialize `DEFAULT_PRESET_RECIPES` and `DEFAULT_FREE_BREW_RECIPE` into `apps/wearos/app/src/main/assets/preset_recipes.json`, guarded by `watchContract.test.ts` parity assertions.
- **Mobile Wearable DataLayer Bridge (`apps/mobile`):**
  - Created local Expo module `apps/mobile/modules/wear-datalayer/` (`expo-module.config.json`, `android/build.gradle`, `AndroidManifest.xml`, `WearDataLayerModule.kt`, `PhoneWearListenerService.kt`, `src/index.ts`) wrapping Google Play Services `CapabilityClient`, `DataClient`, `MessageClient`, and `WearableListenerService` with `MESSAGE_RECEIVED` / `DATA_CHANGED` intent filters for `/brewlog`. Scoped `.gitignore` `android/` and `ios/` ignores to `/apps/mobile/android/` and `/apps/mobile/ios/` so local module native sources remain tracked while generated prebuild outputs stay ignored.
  - Added `apps/mobile/src/lib/watchSync/` (`types.ts`, `watchSync.android.ts`, `watchSync.ios.ts`, `watchSync.ts`, `index.ts`) using `requireOptionalNativeModule('WearDataLayer')` so Expo Go and iOS safely no-op without throwing.
  - Mounted `useWatchLibrarySync` inside `RecipeProvider` (`RecipeContext.tsx`) to passively replicate `[...customRecipes, ...DEFAULT_PRESET_RECIPES]` alongside `weightUnit` and `temperatureUnit` after hydration with snapshot deduplication.
  - Added `applyRemoteState` + `getElapsedMs` to `useMobileBrewTimer.ts` and `useWatchTimerSync.ts` wired into `TimerScreen` (`apps/mobile/app/(tabs)/index.tsx`) so only active phone-started brews emit `/brewlog/command` updates and apply watch pause/resume/split/finish/reset updates with `sessionId` + `updatedAtEpochMs` echo/foreign-session guards.
- **Native Wear OS Companion (`apps/wearos`):**
  - Scaffolded Gradle (`9.4.1`) + AGP (`9.2.1`) + Kotlin (`2.2.21`) app (`applicationId = "com.brewlog.app"`, `minSdk = 30`, `targetSdk = 35`, `compileSdk = 35`) sharing `apps/mobile/android/app/debug.keystore` when present, declaring `brewlog_wear_app` in `res/values/wear.xml`, and defining Tactile Dark Craft tokens (`BrewLogWearTheme.kt`) and `kotlinx.serialization` models (`WatchContractModels.kt`).
  - Implemented `RecipeRepository` (`data/RecipeRepository.kt`) with bundled `preset_recipes.json` fallback and atomic temp-file + `Files.move` persistence to `synced_recipes.json` rejecting corrupt, unsupported, empty, or stale (`<= current.updatedAtEpochMs`) snapshots.
  - Implemented `BrewHapticEngine` (`COUNTDOWN_TICK`, `STAGE_POUR_START`, `STAGE_SETTLE`, `BREW_COMPLETE`, `PHONE_SYNC_ALERT`, `TAP` waveforms with amplitude-control fallback and toggleable `isEnabled`) and drift-free `BrewTimerEngine` (elapsed time via `TimerClock`, stage progression, `3-2-1` countdown lead-ins, Free Brew splits, remote epoch extrapolation without replaying past stage haptics, and `clearWatchSessionLocal()`).
  - Implemented `BrewTimerForegroundService` (`foregroundServiceType="specialUse"` + `OngoingActivity` status updates, graceful `POST_NOTIFICATIONS` degradation), `WearDataLayerClient`, `WearDataLayerService`, and `PhoneSyncCoordinator` (routing phone starts into heads-up notifications when idle vs. `"Switch to Phone Brew"` conflict notifications when a standalone watch brew is active).
  - Implemented Wear Compose screens (`HomeScreen`, `PreBrewScreen`, `ActiveBrewScreen` with `#000000` OLED `AmbientLifecycleObserver` mode, and `BrewCompleteScreen` where `"Done"` clears watch state locally without sending `reset` to `apps/mobile`) and `SwipeDismissableNavHost` navigation in `MainActivity`.

## Privacy, Security & Reliability Safeguards
- **Same-App Signing & Foreground Compliance:** `apps/wearos` and `apps/mobile` share `com.brewlog.app` and `debug.keystore`; `BrewTimerForegroundService` uses `specialUse` with `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` and degrades cleanly if `POST_NOTIFICATIONS` is denied, avoiding `SYSTEM_ALERT_WINDOW` or `USE_FULL_SCREEN_INTENT`.
- **Echo & Conflict Protection:** Watch-started standalone brews keep `isPhoneLinkedSession = false` and stay local; phone-initiated starts during an active standalone brew trigger a deduplicated `"Switch to Phone Brew"` conflict notification (using an Activity `PendingIntent` targeting `MainActivity` directly rather than a Service trampoline) instead of clobbering the watch timer; `PhoneSyncCoordinator` tracks seen `(sessionId, updatedAtEpochMs)` timestamps and dismissed/finished session IDs across `clearSessionLocal()` so stale `/brewlog/active_session` items never resurrect completed brews; phone-initiated `reset` clears the phone-linked watch session and returns to `HomeScreen`; and `BrewCompleteScreen` `"Done"` clears only watch state so phone post-brew actions remain intact. `BrewTimerForegroundService` holds a bounded `PARTIAL_WAKE_LOCK` while running so Ambient mode does not stall stage haptics, and promotes to foreground safely before stopping when idle.
- **Resilient Local Persistence:** Atomic writes and schema/timestamp/non-empty checks prevent premature hydration or truncated storage from wiping watch recipes.

## Automated Verification Evidence
- `npm run typecheck`: Passed with 0 errors across `@brewlog/core`, `@brewlog/supabase`, `@brewlog/ui`, `@brewlog/mobile`, and `@brewlog/web`.
- `npm test`:
  - `@brewlog/core`: 9 files, 107/107 tests passed (`watchContract.test.ts`: 5/5 passed).
  - `@brewlog/supabase`: 5 files, 41/41 tests passed.
  - `@brewlog/ui`: 14 files, 81/81 tests passed.
  - `@brewlog/mobile`: 64 files, 583/583 tests passed (`watchSync.test.ts`: 3/3, `useWatchLibrarySync.test.ts`: 3/3, `useWatchTimerSync.test.ts`: 4/4, `useMobileBrewTimer.test.ts`: 11/11).
  - `@brewlog/web`: 32 files, 336/336 tests passed.
- `cd apps/wearos && ./gradlew :app:testDebugUnitTest :app:assembleDebug`: Passed (28/28 unit and Robolectric Compose UI tests at `192dp` and `227dp` round qualifiers across `WatchContractModelsTest`, `RecipeRepositoryTest`, `BrewHapticEngineTest`, `BrewTimerEngineTest`, `PhoneSyncCoordinatorTest`, `BrewTimerForegroundServiceTest`, and `WearScreensTest`, plus clean `app-debug.apk` build).
- `cd apps/mobile && npx expo prebuild --platform android` + `./gradlew :wear-datalayer:compileDebugKotlin :app:processDebugMainManifest`: Verified `wear-datalayer` autolinks, compiles Kotlin, and merges `com.brewlog.weardatalayer.PhoneWearListenerService` into the mobile debug `AndroidManifest.xml`.
- `check_no_emoji.py`: Verified 0 emojis across created/modified files.
- **Not run in this environment:** Live paired Android + Wear OS emulator integration (`adb devices` reported 0 attached devices/emulators).
