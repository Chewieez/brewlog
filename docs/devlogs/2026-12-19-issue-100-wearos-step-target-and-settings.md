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
  - Added a `Settings` row with a leading gear icon (`ic_settings_gear.xml`, no `Haptics` subtitle) at the bottom of `HomeScreen`.
  - Removed `hapticsEnabled` and `onToggleHaptics` from `ActiveBrewScreen`.
- **Guided Recipe Dial, Ambient Mode & Below-the-Fold Details (`ActiveBrewScreen.kt`):**
  - Added pure internal helpers: `resolveGuidedStepTargetSecond`, `resolveStageTimelineStatus`, `formatGuidedStepWindow`, and `buildTargetReadoutAnnotatedString`, leaving `BrewTimerEngine` and `BrewTimerUiState` untouched.
  - Replaced `-> {weight}` on active and ambient Guided Recipe dials with `{weight} by {MM:SS}` (neutral `ForegroundSecondary` numbers with copper `Accent` / `AmbientAccent` `" by "`), falling back to `recipe.totalTimeSeconds` during post-final-stage tails and `nextStage.startSecond` during non-final inter-stage gaps.
  - Kept the 1-line stage header (`idx/total • stageName`) and always show the reserved `Next:` / instruction line when non-blank (including when paused on `192dp`), eliminating both the blank paused band and vertical `Pause` -> `Resume` shift.
  - Ordered Guided Recipe below-the-fold content as `Reset` -> `Current Step` (title, water target, `{start} - {end} ({duration}s)` plus `" · Finish by {target}"` during post-stage tails or `" · Next at {target}"` during non-final inter-stage gaps, full `instruction` when non-blank) -> `Stages (n/total)` (`Done` / `Now` / upcoming rows with prefixed `stage_${stage.id}` keys).

## Safeguards & Design Notes

- Zero changes to DataLayer sync payloads or `BrewTimerEngine` tick/haptic logic.
- Updated `PreBrewScreen`'s dose-to-water summary from orange `30g -> 500g` to neutral `ForegroundSecondary` `30g dose • 500g water` so no `->` strings remain anywhere in the Wear OS UI.
- Full `1.dp` borders and explicit `"Done"` / `"Now"` text labels distinguish stage states without one-sided accent bars or color-only indicators.
- `BrewHapticEngine` keeps default constructor arguments so existing callers and tests remain compatible.

## Verification Evidence

- **Gradle Build & Unit Tests (`./apps/wearos/gradlew -p apps/wearos :app:assembleDebug :app:testDebugUnitTest`):**
  - `BUILD SUCCESSFUL`
  - XML report totals: **60 tests, 0 failures, 0 errors, 0 skipped**:
    - `RecipeRepositoryTest`: 4/4
    - `PhoneSyncCoordinatorTest`: 10/10
    - `BrewHapticEngineTest`: 3/3 (including `respectsInitialEnabledStateAndNotifiesPersistenceCallback` and idempotent `setEnabled` guard)
    - `WatchContractModelsTest`: 3/3
    - `BrewTimerForegroundServiceTest`: 3/3
    - `BrewTimerEngineTest`: 11/11 (including watch-ahead/behind clock-skew calibration, repeated `START(0)` preserving tighter skew, delayed start tightening on faster packet, and uncalibrated mid-stage join fallback)
    - `WearScreensTest`: 26/26 (covering Outfit `tnum` + `FontWeight.Normal` typography, WCAG AA contrast checks including `PreBrewScreen` stage start time, `SettingsScreen` toggle, `HomeScreen` `Settings` row with gear icon and no `Haptics` subtitle, scroll-to-top after active session clears, scroll preservation when session is unchanged, `PreBrewScreen` `192dp` imperial summary wrap, whitespace-only dial instruction omission, `resolveGuidedStepTargetSecond` / `formatGuidedStepWindow` including inter-stage gaps / `resolveStageTimelineStatus`, active/ambient target color assertions, `targetSecond = null` omission, `227dp` Guided Recipe dial + `Reset` -> `Current Step` -> `Stages` ordering & badge pairing, post-final-stage tail UI, `192dp` paused `Next:` visibility + imperial `10.6 oz by 02:00` + ambient + blank instruction, `Pause`/`Resume` vertical-position stability on `192dp` and `227dp`, `RECIPE` `Start`/`Pause` stability on `192dp`, and `FREE_BREW` `Split`/`Finish` + `Pause`/`Resume` stability on `192dp`)
- **Whole-Branch Code Review Fixes:**
  - Explicitly set `fontWeight = FontWeight.Normal` on `BrewLogWearTypography.numeralExtraLarge..numeralExtraSmall` (Wear M3 defaults were `550–580`).
  - Styled target numbers with `ForegroundSecondary` (8.33:1 on `#000000`, brighter than `AmbientAccent` `#B87042` at 5.43:1 on `#000000`) and active target numbers with `ForegroundSecondary` (paired with `Accent` `" by "`).
  - Raised small-text contrast tokens across `SettingsScreen` (`Off` label), `ActiveBrewScreen` `nextText`, and `PAST` stage rows to `ForegroundSecondary` (7.22:1 on `Panel`, 7.70:1 on `Canvas`).
  - Preserved tighter `phoneClockSkewMs` on repeated `START(0)` in `BrewTimerEngine`, wrapped `PreBrewScreen` dose/water summary to 2 lines (`13.sp`) for `192dp` imperial fit, and updated `resolveGuidedStepTargetSecond` / `formatGuidedStepWindow` to target `nextStage.startSecond` (`" · Next at MM:SS"`) during non-final inter-stage gaps.
  - Tightened `WearScreensTest` assertions for ordering, paired stage badges, `192dp` paused `"Next:"` visibility, blank instruction, post-final-stage tail UI, null target, and `HomeScreen` `Settings` gear icon with no `Haptics` subtitle.
- **Emulator Visual Verification (`Wear_OS_XL_Round` / `emulator-5554`, `480x480` @ `320dpi`):**
  - Installed `app-debug.apk` explicitly with `adb -s emulator-5554`.
  - Verified `HomeScreen` (`03:30 · 30g/500g` in Outfit, `Settings` / `Haptics: On`), `SettingsScreen` toggling `Haptics` Off -> returning to `HomeScreen` (`Haptics: Off`) -> restoring On, `PreBrewScreen` (`Ultimate V60`, initially verified with `30g -> 500g` and later updated to `30g dose • 500g water`), `ActiveBrewScreen` Stage 1 running (`1/5 • Bloom`, `60g by 00:45`, `Next: Main Pour Phase 1 (60%)`), paused (`Resume` + `Finish` cleanly inside bezel), and below-the-fold `Reset` -> `Current Step` -> `Stages` (`1. Bloom` `Done`, `2. Main Pour Phase 1` `Now` + `300g`).
  - **Live-verification fix:** Caught long stage caption `2/5 • Main Pour Phase 1 (60%)` touching the subtle inner total-progress arc on round viewports; added `Modifier.padding(horizontal = if (compactViewport) 20.dp else 28.dp)` on `stageCaption`, `Modifier.padding(horizontal = if (compactViewport) 6.dp else 8.dp)` on `nextText`, and `Modifier.padding(horizontal = 16.dp)` on ambient `stageText`. Rebuilt, reinstalled, re-ran `WearScreensTest`, and re-verified Stage 2 (`01:00`, `2/5 • Main Pour Phase 1 ...`) clears the inner ring cleanly with margin on both sides.
  - Note: True `onEnterAmbient` AOD did not trigger from `KEYCODE_SLEEP` on this emulator (it held the dimmed interactive preview); `AmbientActiveBrewFace` layout and luminance hierarchy remain verified by Robolectric tests in `WearScreensTest`.
- **Small Round Emulator Verification (`Wear_OS_Small_Round` / `emulator-5554`, `384x384` @ `320dpi`, `192dp`):**
  - Verified `HomeScreen`, `PreBrewScreen` (`30g dose • 500g water` single line cleanly centered), `ActiveBrewScreen` running (`1/5 • Bloom`, `60g by 00:45`, `Next: Main Pour Phase 1...`), paused (`Resume` + `Finish` comfortably inside inner ring), and below-the-fold `Reset` -> `Current Step` -> `Stages (1/5)`.
  - Bumped `compactViewport` `nextText` horizontal padding from `6.dp` to `12.dp` so long `Next:` labels clear the 60-tick ring cleanly on both sides.
  - Reserved fixed heights on the dial for the `Next:` line (`12.dp` on `compactViewport`, `13.dp` otherwise) and secondary action slot (`30.dp` on `compactViewport`, `36.dp` otherwise) so toggling `Pause` -> `Resume` (and showing `Finish`) no longer shifts the primary button vertically.
  - **192dp bezel-clearance fix (`>=50%` progress review):** Verified on `Wear_OS_Small_Round` using the 45s Flair 58 preset that the initial reserved-slot stack reached `y=[19.0, 175.0]dp` (`Finish` pill `max_r = 84.23dp`, crossing the `75.50dp` inner progress arc and `78.50dp` major ticks) and left an empty `13.dp` band while paused. Removed `showNextLine` pause suppression, compacted `compactViewport` metrics (`stageCaption` `11.sp` / `38.dp` inset, clock `30.sp` inside an unclipped `24.dp` slot since Outfit's font metrics measure `~38.dp` for `~20.5.dp` glyphs, target `12.5.sp`, `Next:` `10.5.sp` / `12.dp` / `14.dp` inset, primary `0.62f × 31.dp`, gap `3.dp`, secondary `0.50f × 30.dp`). Re-verified visually at `00:37` running and `00:44` paused (`98%` progress): `Pause` and `Resume` stay locked at `y=[97.5, 128.5]dp`, `stageCaption` `max_r = 71.63dp` (`+3.87dp` inside inner arc), and `Finish` `max_r = 70.26dp` (`+5.24dp` inside inner arc).
  - Replaced the `HomeScreen` `Settings` row `Haptics: On/Off` subtitle with a leading gear icon (`ic_settings_gear.xml`, `ForegroundSecondary`), removed the unused `hapticsEnabled` parameter from `HomeScreen`, and verified visually on `Wear_OS_Small_Round` (`small-15-settings-gear.png`).
  - Raised `PreBrewScreen` stage start time (`11.sp`) from `ForegroundMuted` to `ForegroundSecondary` (`7.22:1` on `Panel`), removing the last text usage of `ForegroundMuted` in `apps/wearos`. Note: on `192dp`, visual pill heights (`31.dp` primary, `30.dp` secondary) remain below `48.dp` to clear the `75.5.dp` inner progress arc; Wear M3 `Button` still expands interactive touch bounds to `48.dp` (`uiautomator`: `Pause/Resume` `[98,178][286,274]`, `Finish` `[116,245][268,341]`, overlapping slightly in the vertical dead zone while routing taps inside each visible pill to that control).
- **Physical Watch Verification (`SM_L705U`, `192.168.68.91:39339`):**
  - Signed with the matching mobile debug keystore (`apps/mobile/android/app/debug.keystore`, `SHA-256: fac61745...33b9c`) so Wearable DataLayer sync works bidirectionally with the phone app.
  - Fixed `HomeScreen` scroll drift after stopping a phone-started timer by scrolling `TransformingLazyColumn` back to index `0` when an active session clears (`rememberSaveable` + `LaunchedEffect`), preserving browse scroll position when returning from `PreBrewScreen` or `SettingsScreen`.
  - Fixed 2–3s phone-to-watch start jump caused by wall-clock skew (`watch - mac = +3,959 ms` measured on `SM_L705U`) by calibrating per-session `phoneClockSkewMs` inside `BrewTimerEngine.applyRemoteCommand()` (fresh `START` at `elapsedMs == 0L` sets `phoneClockSkewMs = rawSkewMs` and starts at `0L`; subsequent commands tighten the skew offset via `minOf` and extrapolate only transit delay above the calibrated offset).
