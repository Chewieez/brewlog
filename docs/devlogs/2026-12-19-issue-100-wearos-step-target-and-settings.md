# Issue #100: Wear OS Guided Recipe Step Target, Details & Watch Settings

**Date:** 2026-12-19  
**Issue:** [#100 — ui(wearos): show step target timestamp and step details during Guided Recipe brew](https://github.com/Chewieez/brewlog/issues/100)  
**Spec:** [2026-12-19-wearos-guided-step-target-and-details-design.md](../superpowers/specs/2026-12-19-wearos-guided-step-target-and-details-design.md)  
**Plan:** [2026-12-19-wearos-guided-step-target-and-details.md](../superpowers/plans/2026-12-19-wearos-guided-step-target-and-details.md)

## Executive Summary

During an active Guided Recipe brew on Wear OS (`ActiveBrewScreen`), the count-up clock showed elapsed time and `-> {weight}`, leaving brewers unable to tell what timestamp the current step was counting toward or read full step instructions and upcoming stages once a brew started. In addition, Wear OS numerals still used `JetBrains Mono` instead of the `Outfit` tabular numerals used across web and mobile, and the global `Haptics` toggle lived inside `ActiveBrewScreen` on every brew.

This change updates the Wear OS app to surface `{weight} by {MM:SS}` on both the active and ambient dials, adds below-the-fold step instructions and stage timeline states below `Reset`, switches all Wear OS numerals to Outfit Regular (`tnum`), and moves `Haptics` into a dedicated persisted `SettingsScreen`.

## Architecture & Deliverables

- **Typography (`apps/wearos/.../theme/BrewLogWearTheme.kt`):**
  - Switched `BrewLogWearColors.TimerNumeralStyle` (`FontWeight.Normal`, `fontFeatureSettings = "tnum"`) and `numeralExtraLarge` through `numeralExtraSmall` from `JetBrainsMonoFontFamily` to `OutfitFontFamily` using bundled `outfit_*.ttf` assets.
- **Watch Settings & Haptics Persistence (`BrewHapticEngine.kt`, `BrewLogWearApplication.kt`, `SettingsScreen.kt`, `HomeScreen.kt`, `MainActivity.kt`):**
  - Added optional `initialEnabled` and `onEnabledChanged` parameters to `BrewHapticEngine` and backed it with `SharedPreferences` (`brewlog_wear_prefs` / `haptics_enabled`, default `true`).
  - Created `SettingsScreen` (`ROUTE_SETTINGS = "settings"`) inside `SwipeDismissableNavHost` with the `Haptics` `SwitchButton`.
  - Added a `Settings` row (`Haptics: On` / `Haptics: Off`) at the bottom of `HomeScreen`.
  - Removed `hapticsEnabled` and `onToggleHaptics` from `ActiveBrewScreen`.
- **Guided Recipe Dial, Ambient Mode & Below-the-Fold Details (`ActiveBrewScreen.kt`):**
  - Added pure internal helpers: `resolveGuidedStepTargetSecond`, `resolveStageTimelineStatus`, `formatGuidedStepWindow`, and `buildTargetReadoutAnnotatedString`, leaving `BrewTimerEngine` and `BrewTimerUiState` untouched.
  - Replaced `-> {weight}` on active and ambient Guided Recipe dials with `{weight} by {MM:SS}` (accented weight & timestamp with secondary/muted `" by "`), falling back to `recipe.totalTimeSeconds` during post-final-stage tails.
  - Kept the 1-line stage header (`idx/total • stageName`) and `Next:` line behavior (hidden only when paused on `192dp` so `Resume` + `Finish` fit without hiding `{weight} by {MM:SS}`).
  - Ordered Guided Recipe below-the-fold content as `Reset` -> `Current Step` (title, water target, `{start} - {end} ({duration}s)` plus `" · Finish by {target}"` during post-stage tails, full `instruction` when non-blank) -> `Stages (n/total)` (`Done` / `Now` / upcoming rows with prefixed `stage_${stage.id}` keys).

## Safeguards & Design Notes

- Zero changes to DataLayer sync payloads, `BrewTimerEngine` tick/haptic logic, or `PreBrewScreen`'s `18g -> 300g` dose-to-water summary.
- Full `1.dp` borders and explicit `"Done"` / `"Now"` text labels distinguish stage states without one-sided accent bars or color-only indicators.
- `BrewHapticEngine` keeps default constructor arguments so existing callers and tests remain compatible.

## Verification Evidence

- **Gradle Build & Unit Tests (`./apps/wearos/gradlew -p apps/wearos :app:assembleDebug :app:testDebugUnitTest`):**
  - `BUILD SUCCESSFUL`
  - XML report totals: **46 tests, 0 failures, 0 errors, 0 skipped**:
    - `RecipeRepositoryTest`: 4/4
    - `PhoneSyncCoordinatorTest`: 10/10
    - `BrewHapticEngineTest`: 3/3 (including new `respectsInitialEnabledStateAndNotifiesPersistenceCallback`)
    - `WatchContractModelsTest`: 3/3
    - `BrewTimerForegroundServiceTest`: 3/3
    - `BrewTimerEngineTest`: 6/6
    - `WearScreensTest`: 17/17 (covering Outfit `tnum` + `FontWeight.Normal` typography, `SettingsScreen` toggle, `HomeScreen` `Settings` row for On/Off, `resolveGuidedStepTargetSecond` / `formatGuidedStepWindow` / `resolveStageTimelineStatus`, ambient target separator luminance, `targetSecond = null` omission, `227dp` Guided Recipe dial + `Reset` -> `Current Step` -> `Stages` ordering & badge pairing, post-final-stage tail UI, and `192dp` paused `Next:` suppression + imperial `10.6 oz by 02:00` + ambient + blank instruction)
- **Whole-Branch Code Review Fixes:**
  - Explicitly set `fontWeight = FontWeight.Normal` on `BrewLogWearTypography.numeralExtraLarge..numeralExtraSmall` (Wear M3 defaults were `550–580`).
  - Dimmed ambient `" by "` separator (`ambientTargetMutedColor()` = `AmbientAccent.copy(alpha = 0.7f)`) so `{weight}` and `{MM:SS}` remain brighter than `" by "` on `#000000`.
  - Tightened `WearScreensTest` assertions for ordering, paired stage badges, `192dp` paused `"Next:"` suppression, blank instruction, post-final-stage tail UI, null target, and `HomeScreen` `"Haptics: Off"`.
- **Emulator Visual Verification (`Wear_OS_XL_Round`):**
  - Blocked on missing local AVD system image: `/Users/greglawrence/Library/Android/sdk/system-images/android-37.0/android-wear-signed/` is empty (`arm64-v8a/` directory missing) and `cmdline-tools`/`sdkmanager` is not installed on this host, so `emulator -avd Wear_OS_XL_Round` exited with `FATAL | Cannot find AVD system path`. Re-download the Wear OS `android-37.0` `arm64-v8a` image in Android Studio SDK Manager to perform live emulator screenshot verification.
