# Wear OS Guided Recipe Step Target, Details & Settings Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Show the current step's target timestamp (`{weight} by {MM:SS}`), full step instructions, and stage timeline on the Wear OS Guided Recipe active brew screen; align Wear OS numerals to Outfit Regular (`tnum`); and move the global `Haptics` toggle into a persisted Watch `SettingsScreen`.

**Architecture:** Keep `BrewTimerEngine` and `BrewTimerUiState` untouched by computing step target timestamps, window labels, and stage statuses with pure internal helpers in `ActiveBrewScreen.kt`. Update `BrewLogWearTheme.kt` once so every Wear OS screen switches from JetBrains Mono to Outfit Regular tabular numerals. Persist `BrewHapticEngine` state via an optional callback wired to `SharedPreferences` in `BrewLogWearApplication.kt`, and expose it in a new `SettingsScreen` route reachable from `HomeScreen`.

**Tech Stack:** Kotlin, Jetpack Compose for Wear OS (`androidx.wear.compose` 1.5.6, Material 3, Navigation), JUnit 4 + Robolectric (SDK 34), Android `Wear_OS_XL_Round` AVD (`adb -s emulator-...`).

**Spec:** [2026-12-19-wearos-guided-step-target-and-details-design.md](file:///Users/greglawrence/orca/workspaces/brewlog/100-ui-wearos-show-step-target-timestamp-and/docs/superpowers/specs/2026-12-19-wearos-guided-step-target-and-details-design.md)

## Global Constraints

- Zero emoji anywhere in UI, code, tests, comments, or commit messages.
- Use `OutfitFontFamily` with `fontFeatureSettings = "tnum"` and `FontWeight.Normal` (`400`) on numerals (`TimerNumeralStyle` and `numeralExtraLarge`..`numeralExtraSmall`); do not use `JetBrainsMonoFontFamily` for numbers.
- No new font assets (use bundled `outfit_regular.ttf`, `outfit_medium.ttf`, `outfit_semibold.ttf`, `outfit_bold.ttf`).
- No one-sided accent borders on cards; use full `1.dp` borders or surface separation, and convey stage status with text labels + surface/border + color.
- Keep `ActiveBrewScreen` fitting cleanly without clipping on both `192dp` (`w192dp-h192dp-round`) and `227dp` (`w227dp-h227dp-round`) round viewports across running, paused (`Finish` visible), reset (`00:00`), and ambient states.
- Keep `PreBrewScreen`'s `18g -> 300g` dose-to-water summary unchanged.
- Do not change timer count-up direction, `BrewTimerEngine`, `BrewTimerUiState`, or DataLayer sync schemas.
- Target `Wear_OS_XL_Round` explicitly via `adb -s emulator-...` (a physical watch may also be connected).

## Review Focus

- **Imperial water target width on `192dp` (`10.6 oz by 01:15`):** Must remain single-line and legible without clipping into the inner bezel ring on `w192dp-h192dp-round` in both active and ambient modes.
- **Post-final-stage tail (`elapsedSeconds >= stageEnd` while `< recipe.totalTimeSeconds`, e.g., `preset-aeropress-inverted` at `02:15`):** Dial target falls back to `totalTimeSeconds` (`02:30`), `Current Step` appends `" · Finish by 02:30"`, and the final stage stays `ACTIVE` (`Now`) instead of turning all rows `Done`.
- **Stage with blank `instruction` or `durationSeconds <= 0`:** `Current Step` omits an empty instruction text node, and `resolveGuidedStepTargetSecond` falls back to `recipe.totalTimeSeconds.takeIf { it > 0 }` (or `null`, rendering `{weight}` alone).
- **Duplicate/collision-free LazyColumn keys:** Stage timeline items use `key = { _, stage -> "stage_${stage.id}" }` so they cannot collide with fixed keys (`"action_reset"`, `"current_step_card"`, `"bottom_spacer"`).
- **Paused `192dp` layout keeps `{weight} by {MM:SS}` visible:** When `!isRunning && elapsedMs > 0L` on `compactViewport`, only the `Next:` line is hidden to fit `Resume` + `Finish`; the target row stays displayed.

---

## File Structure

- Modify: `apps/wearos/app/src/main/java/com/brewlog/app/theme/BrewLogWearTheme.kt` — switch `TimerNumeralStyle` and `numeral*` typography from `JetBrainsMonoFontFamily` to `OutfitFontFamily` (`tnum`, `FontWeight.Normal`).
- Modify: `apps/wearos/app/src/main/java/com/brewlog/app/haptics/BrewHapticEngine.kt` — add optional `initialEnabled` and `onEnabledChanged` parameters for persistence.
- Modify: `apps/wearos/app/src/main/java/com/brewlog/app/BrewLogWearApplication.kt` — wire `brewlog_wear_prefs` / `haptics_enabled` `SharedPreferences` persistence into `hapticEngine`.
- Create: `apps/wearos/app/src/main/java/com/brewlog/app/ui/SettingsScreen.kt` — Wear Material 3 settings screen hosting the `Haptics` `SwitchButton`.
- Modify: `apps/wearos/app/src/main/java/com/brewlog/app/ui/HomeScreen.kt` — add `hapticsEnabled` and `onOpenSettings` parameters and a `Settings` row at the bottom of the list.
- Modify: `apps/wearos/app/src/main/java/com/brewlog/app/ui/ActiveBrewScreen.kt` — remove `Haptics`, add pure stage target/timeline helpers, update dial hero and `AmbientActiveBrewFace` to `{weight} by {MM:SS}`, and render `Reset` -> `Current Step` -> `Stages` below the fold in Guided Recipe mode.
- Modify: `apps/wearos/app/src/main/java/com/brewlog/app/MainActivity.kt` — add `ROUTE_SETTINGS` destination, wire `HomeScreen.onOpenSettings`, and drop `hapticsEnabled`/`onToggleHaptics` args from `ActiveBrewScreen`.
- Modify: `apps/wearos/app/src/test/java/com/brewlog/app/haptics/BrewHapticEngineTest.kt` — cover `initialEnabled` and `onEnabledChanged`.
- Modify: `apps/wearos/app/src/test/java/com/brewlog/app/ui/WearScreensTest.kt` — update `ActiveBrewScreen` / `HomeScreen` call sites and add coverage for Outfit numerals, dial/ambient `{weight} by {MM:SS}`, post-stage tail, `Current Step`, `Stages` states, `Reset` ordering, `HomeScreen` `Settings` entry, and `SettingsScreen` toggle.
- Docs (Milestone completion per `AGENTS.md`): `README.md`, `docs/ROADMAP.md`, `docs/devlogs/2026-12-19-issue-100-wearos-step-target-and-settings.md`.

---

### Task 1: Switch Wear OS Numeral Typography to Outfit Regular (`tnum`)

**Files:**
- Modify: `apps/wearos/app/src/main/java/com/brewlog/app/theme/BrewLogWearTheme.kt`
- Test: `apps/wearos/app/src/test/java/com/brewlog/app/ui/WearScreensTest.kt`

**Interfaces:**
- Produces: `BrewLogWearColors.TimerNumeralStyle` with `fontFamily = OutfitFontFamily`, `fontFeatureSettings = "tnum"`, `fontWeight = FontWeight.Normal`, and `BrewLogWearTypography.numeral*` using `OutfitFontFamily` + `"tnum"`.

- [ ] **Step 1: Write the failing typography test in `WearScreensTest.kt`**

Add a test `wearThemeUsesOutfitTabularNumeralsInsteadOfJetBrainsMono()` that checks `BrewLogWearColors.TimerNumeralStyle.fontFamily == BrewLogWearColors.OutfitFontFamily`, `BrewLogWearColors.TimerNumeralStyle.fontFeatureSettings == "tnum"`, `BrewLogWearColors.TimerNumeralStyle.fontWeight == FontWeight.Normal`, and verifies inside `BrewLogWearTheme { ... }` that `MaterialTheme.typography.numeralLarge.fontFamily`, `numeralMedium.fontFamily`, and `numeralSmall.fontFamily` equal `BrewLogWearColors.OutfitFontFamily` with `"tnum"`.

- [ ] **Step 2: Run the targeted test to verify it fails**

Run: `cd apps/wearos && ./gradlew :app:testDebugUnitTest --tests "com.brewlog.app.ui.WearScreensTest.wearThemeUsesOutfitTabularNumeralsInsteadOfJetBrainsMono"`
Expected: FAIL because `TimerNumeralStyle` and `numeral*` currently use `JetBrainsMonoFontFamily` and `FontWeight.Bold`.

- [ ] **Step 3: Update `BrewLogWearTheme.kt`**

Change `BrewLogWearColors.TimerNumeralStyle` to `fontFamily = OutfitFontFamily`, `fontFeatureSettings = "tnum"`, `fontWeight = FontWeight.Normal`. Update `numeralExtraLarge`, `numeralLarge`, `numeralMedium`, `numeralSmall`, and `numeralExtraSmall` in `BrewLogWearTypography` to `fontFamily = BrewLogWearColors.OutfitFontFamily` (keeping `fontFeatureSettings = "tnum"`). Leave `JetBrainsMonoFontFamily` defined only if referenced elsewhere, or keep untouched if unused cleanup isn't needed.

- [ ] **Step 4: Run the targeted test to verify it passes**

Run: `cd apps/wearos && ./gradlew :app:testDebugUnitTest --tests "com.brewlog.app.ui.WearScreensTest.wearThemeUsesOutfitTabularNumeralsInsteadOfJetBrainsMono"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add apps/wearos/app/src/main/java/com/brewlog/app/theme/BrewLogWearTheme.kt apps/wearos/app/src/test/java/com/brewlog/app/ui/WearScreensTest.kt
git commit -m "style(wearos): switch timer numerals to Outfit Regular tabular figures"
```

---

### Task 2: Add Haptics Persistence Hook & Create `SettingsScreen`

**Files:**
- Modify: `apps/wearos/app/src/main/java/com/brewlog/app/haptics/BrewHapticEngine.kt`
- Modify: `apps/wearos/app/src/main/java/com/brewlog/app/BrewLogWearApplication.kt`
- Create: `apps/wearos/app/src/main/java/com/brewlog/app/ui/SettingsScreen.kt`
- Test: `apps/wearos/app/src/test/java/com/brewlog/app/haptics/BrewHapticEngineTest.kt`
- Test: `apps/wearos/app/src/test/java/com/brewlog/app/ui/WearScreensTest.kt`

**Interfaces:**
- Produces:
  - `BrewHapticEngine(performer: HapticPerformer, initialEnabled: Boolean = true, onEnabledChanged: (Boolean) -> Unit = {})`
  - `SettingsScreen(hapticsEnabled: Boolean, onToggleHaptics: (Boolean) -> Unit)`
  - `BrewLogWearApplication` preference store: `getSharedPreferences("brewlog_wear_prefs", Context.MODE_PRIVATE)`, key `"haptics_enabled"`, default `true`.

- [ ] **Step 1: Write failing tests in `BrewHapticEngineTest.kt` and `WearScreensTest.kt`**

In `BrewHapticEngineTest.kt`, add `respectsInitialEnabledStateAndNotifiesPersistenceCallback()`:
- Construct `BrewHapticEngine(performer, initialEnabled = false, onEnabledChanged = { changes.add(it) })`.
- Assert `!engine.isEnabled.value`, `engine.emit(HapticCue.TAP)` records nothing.
- Call `engine.setEnabled(true)` and `engine.setEnabled(false)`; assert `changes == listOf(true, false)` and `performer.recorded` only contains events emitted while enabled.

In `WearScreensTest.kt`, add `settingsScreenTogglesHapticsBetweenOnAndOff()` (under `w192dp-h192dp-round`):
- Render `SettingsScreen(hapticsEnabled = enabled, onToggleHaptics = { enabled = it })`.
- Assert `"Settings"`, `"Haptics"`, and `"On"` are displayed.
- Click `"Haptics"`, wait for idle, assert `!enabled` and `"Off"` is displayed.

- [ ] **Step 2: Run the targeted tests to verify they fail**

Run: `cd apps/wearos && ./gradlew :app:testDebugUnitTest --tests "com.brewlog.app.haptics.BrewHapticEngineTest" --tests "com.brewlog.app.ui.WearScreensTest.settingsScreenTogglesHapticsBetweenOnAndOff"`
Expected: FAIL (constructor params and `SettingsScreen` not defined).

- [ ] **Step 3: Implement `BrewHapticEngine.kt`, `BrewLogWearApplication.kt`, and `SettingsScreen.kt`**

- In `BrewHapticEngine.kt`: add `initialEnabled: Boolean = true` and `private val onEnabledChanged: (Boolean) -> Unit = {}`; initialize `_isEnabled = MutableStateFlow(initialEnabled)`; in `setEnabled(enabled: Boolean)`, update `_isEnabled.value = enabled` and invoke `onEnabledChanged(enabled)`.
- In `BrewLogWearApplication.kt`: lazily read `brewlog_wear_prefs` (`MODE_PRIVATE`) key `"haptics_enabled"` (default `true`) when constructing `hapticEngine`, and persist via `prefs.edit().putBoolean("haptics_enabled", enabled).apply()` in `onEnabledChanged`.
- Create `SettingsScreen.kt`: `ScreenScaffold` + `TransformingLazyColumn` (`contentPadding = PaddingValues(top = 20.dp, bottom = 32.dp, start = 14.dp, end = 14.dp)`), `ListSubHeader` displaying `"Settings"` (`Accent`, `12.sp`, `SemiBold`, `letterSpacing = 0.8.sp`), and the `"Haptics"` `SwitchButton` (`On` / `Off` secondary label, matching the existing styling formerly inside `ActiveBrewScreen.kt`).

- [ ] **Step 4: Run the targeted tests to verify they pass**

Run: `cd apps/wearos && ./gradlew :app:testDebugUnitTest --tests "com.brewlog.app.haptics.BrewHapticEngineTest" --tests "com.brewlog.app.ui.WearScreensTest.settingsScreenTogglesHapticsBetweenOnAndOff"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add apps/wearos/app/src/main/java/com/brewlog/app/haptics/BrewHapticEngine.kt apps/wearos/app/src/main/java/com/brewlog/app/BrewLogWearApplication.kt apps/wearos/app/src/main/java/com/brewlog/app/ui/SettingsScreen.kt apps/wearos/app/src/test/java/com/brewlog/app/haptics/BrewHapticEngineTest.kt apps/wearos/app/src/test/java/com/brewlog/app/ui/WearScreensTest.kt
git commit -m "feat(wearos): add SettingsScreen and persist haptics toggle"
```

---

### Task 3: Add `Settings` Entry to `HomeScreen`

**Files:**
- Modify: `apps/wearos/app/src/main/java/com/brewlog/app/ui/HomeScreen.kt`
- Test: `apps/wearos/app/src/test/java/com/brewlog/app/ui/WearScreensTest.kt`

**Interfaces:**
- Consumes: `hapticsEnabled: Boolean` state from `MainActivity`.
- Produces: `HomeScreen(..., hapticsEnabled: Boolean = true, onOpenSettings: () -> Unit = {})` — Wait: use explicit parameters (no hidden default) `hapticsEnabled: Boolean` and `onOpenSettings: () -> Unit` and update all callers (`MainActivity.kt` in Task 5, `WearScreensTest.kt` here).

- [ ] **Step 1: Update `HomeScreen` test in `WearScreensTest.kt`**

In `homeScreenRendersFreeBrewSavedRecipesAndPresetsOnSmallRoundViewport`, pass `hapticsEnabled = true` and `onOpenSettings = { settingsClicks++ }`, scroll to `"Settings"`, assert `"Settings"` and `"Haptics: On"` are displayed, click `"Settings"`, and assert `settingsClicks == 1`.

- [ ] **Step 2: Run the targeted test to verify it fails**

Run: `cd apps/wearos && ./gradlew :app:testDebugUnitTest --tests "com.brewlog.app.ui.WearScreensTest.homeScreenRendersFreeBrewSavedRecipesAndPresetsOnSmallRoundViewport"`
Expected: FAIL (parameters missing / `"Settings"` node not found).

- [ ] **Step 3: Add `Settings` row at the bottom of `HomeScreen.kt`**

Add `hapticsEnabled: Boolean` and `onOpenSettings: () -> Unit` parameters to `HomeScreen`. Append `item(key = "settings_entry")` at the bottom of `TransformingLazyColumn` (after `Presets`) using `TransformingSurfaceBox` (`Panel`, `PanelBorder`, `RoundedCornerShape(18.dp)`, `onClick = onOpenSettings`) displaying `"Settings"` (`Foreground`, `14.sp`, `SemiBold`) and secondary text `if (hapticsEnabled) "Haptics: On" else "Haptics: Off"` (`ForegroundSecondary`, `11.sp`).

- [ ] **Step 4: Run the targeted test to verify it passes**

Run: `cd apps/wearos && ./gradlew :app:testDebugUnitTest --tests "com.brewlog.app.ui.WearScreensTest.homeScreenRendersFreeBrewSavedRecipesAndPresetsOnSmallRoundViewport"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add apps/wearos/app/src/main/java/com/brewlog/app/ui/HomeScreen.kt apps/wearos/app/src/test/java/com/brewlog/app/ui/WearScreensTest.kt
git commit -m "feat(wearos): add Settings entry row to HomeScreen"
```

---

### Task 4: Guided Recipe Dial Target, Ambient Parity & Below-the-Fold Details in `ActiveBrewScreen`

**Files:**
- Modify: `apps/wearos/app/src/main/java/com/brewlog/app/ui/ActiveBrewScreen.kt`
- Test: `apps/wearos/app/src/test/java/com/brewlog/app/ui/WearScreensTest.kt`

**Interfaces:**
- Consumes: `BrewLogWearColors.TimerNumeralStyle` (Task 1), `WatchStage`, `WatchRecipe`, `BrewTimerUiState`, `formatTimerClock`, `formatWatchWeight`.
- Produces:
  - `ActiveBrewScreen(state: BrewTimerUiState, isAmbient: Boolean, onPauseResume: () -> Unit, onReset: () -> Unit, onSplit: () -> Unit, onFinish: () -> Unit)` (removes `hapticsEnabled` and `onToggleHaptics`).
  - `internal enum class StageTimelineStatus { PAST, ACTIVE, UPCOMING }`
  - `internal fun resolveGuidedStepTargetSecond(stage: WatchStage?, recipe: WatchRecipe, elapsedSeconds: Int): Int?`
  - `internal fun resolveStageTimelineStatus(index: Int, currentStageIndex: Int, isFinished: Boolean): StageTimelineStatus`
  - `internal fun formatGuidedStepWindow(stage: WatchStage, targetSecond: Int?): String`

- [ ] **Step 1: Write failing helper & Compose tests in `WearScreensTest.kt`**

Update existing `ActiveBrewScreen(...)` calls in `WearScreensTest.kt` to drop `hapticsEnabled` and `onToggleHaptics`, update `-> 300g` assertions to `300g by 02:00` (for `customRecipe.stages[1]` `45 + 75 = 120s`), and replace the `"Haptics"` assertion in `activeBrewScreenFreeBrewModeRendersSplitAndHidesFinishUntilPaused` with `onNodeWithText("Haptics").assertDoesNotExist()`.

Add these tests:
1. `resolveGuidedStepTargetSecondAndWindowHandleStandardTailAndZeroDurationStages()`:
   - Standard stage (`s1`, `0..45s`, elapsed `18`) -> `45`, window `"00:00 - 00:45 (45s)"`.
   - Post-final-stage tail (`s2`, `45..120s`, `totalTimeSeconds = 180`, elapsed `135`) -> `180`, window `"00:45 - 02:00 (75s) · Finish by 03:00"`.
   - Zero-duration stage (`durationSeconds = 0`, `totalTimeSeconds = 180`) -> `180`.
   - Null stage with `totalTimeSeconds = 0` -> `null`.
2. `resolveStageTimelineStatusKeepsCurrentStageActiveUntilFinished()`:
   - `index = 0, currentStageIndex = 1, isFinished = false` -> `PAST`.
   - `index = 1, currentStageIndex = 1, isFinished = false` -> `ACTIVE` (including during post-stage tail).
   - `index = 2, currentStageIndex = 1, isFinished = false` -> `UPCOMING`.
   - `index = 1, currentStageIndex = 1, isFinished = true` -> `PAST`.
3. `activeBrewScreenRecipeModeShowsStepTargetAndDetailsBelowResetOn227dp()` (default `w227dp-h227dp-round`, 3-stage recipe at stage index 1, elapsed `60s`):
   - Dial displays `"2/3 • Main Pour"`, `"01:00"`, `"300g by 02:00"`, `"Next: Drawdown"`.
   - Scroll finds `"Reset"` above `"Current Step"`, full active `instruction` text, `"Stages (2/3)"`, and distinct `"Done"` (stage 1) and `"Now"` (stage 2) labels plus stage 3 title.
4. `activeBrewScreenPausedRecipeAndImperialTargetsFitOn192dp()`:
   - `@Config(sdk = [34], qualifiers = "w192dp-h192dp-round")`.
   - Verifies imperial target `"10.6 oz by 02:00"` (from `300.0g` in `WatchWeightUnit.IMPERIAL`) displays cleanly while paused alongside `"Resume"` and `"Finish"` (no `"Next:"` clutter), and mirrors `"10.6 oz by 02:00"` in `AmbientActiveBrewFace`.
   - Also verifies a stage with blank `instruction` renders `"Current Step"` with no crash/empty gap.

- [ ] **Step 2: Run the targeted tests to verify they fail**

Run: `cd apps/wearos && ./gradlew :app:testDebugUnitTest --tests "com.brewlog.app.ui.WearScreensTest"`
Expected: FAIL (removed params, missing helpers, old `-> 300g` string).

- [ ] **Step 3: Update `ActiveBrewScreen.kt`**

Implement in `ActiveBrewScreen.kt`:
1. Remove `hapticsEnabled`, `onToggleHaptics`, the `toggle_haptics` `TransformingLazyColumn` item, and unused `SwitchButton`/`SwitchButtonDefaults` imports.
2. Add internal helpers:
   - `StageTimelineStatus` (`PAST`, `ACTIVE`, `UPCOMING`).
   - `resolveGuidedStepTargetSecond`: if `stage != null && stage.durationSeconds > 0`, compute `stageEnd = stage.startSecond + stage.durationSeconds`; return `recipe.totalTimeSeconds` if `elapsedSeconds >= stageEnd && recipe.totalTimeSeconds > stageEnd`, else `stageEnd`. Otherwise return `recipe.totalTimeSeconds.takeIf { it > 0 }`.
   - `resolveStageTimelineStatus`: `PAST` if `isFinished || index < currentStageIndex`, `ACTIVE` if `!isFinished && index == currentStageIndex`, else `UPCOMING`.
   - `formatGuidedStepWindow`: `"{start} - {end} ({duration}s)"` using `formatTimerClock`, appending `" · Finish by {target}"` when `targetSecond != null && targetSecond > stageEnd`.
   - `buildTargetReadoutAnnotatedString(weightText: String, targetSecond: Int?, primaryColor: Color, mutedColor: Color): AnnotatedString`: renders `weightText` in `primaryColor` (`FontWeight.SemiBold`), `" by "` in `mutedColor` (`FontWeight.Normal`), and `formatTimerClock(targetSecond)` in `primaryColor` (`FontWeight.SemiBold`); or `weightText` alone when `targetSecond == null`.
3. Update `active_dial_hero`:
   - Keep 1-line stage header with ellipsis (`maxLines = 1, overflow = TextOverflow.Ellipsis`).
   - Clock: `32.sp` (`lineHeight = 34.sp`) on `compactViewport`, `40.sp` (`lineHeight = 42.sp`) on `227dp`+, using `TimerNumeralStyle` (Outfit Regular `400`, `tnum`).
   - Guided Recipe target readout: `buildTargetReadoutAnnotatedString(...)` at `13.5.sp` on `compactViewport` / `15.sp` on `227dp`+, `maxLines = 1, overflow = TextOverflow.Ellipsis`, `TimerNumeralStyle` (`tnum`).
   - Keep `Next:` / instruction line behavior (hidden only on `compactViewport` when `!state.isRunning && state.elapsedMs > 0L`).
4. Update `AmbientActiveBrewFace`:
   - Clock at `42.sp` using `TimerNumeralStyle` (`Outfit` Regular `400`, `tnum`).
   - Guided Recipe target readout using `buildTargetReadoutAnnotatedString` with `primaryColor = BrewLogWearColors.AmbientAccent` and `mutedColor = BrewLogWearColors.ForegroundMuted`, `13.sp` on `<210dp` (`BoxWithConstraints`) / `14.sp` default.
5. Below the fold inside `TransformingLazyColumn`:
   - `item(key = "action_reset")`: `Reset` button (first in both modes).
   - When `state.mode == WatchBrewMode.RECIPE`:
     - If `state.currentStage != null`: `ListSubHeader` (`"Current Step"`) + `GuidedCurrentStepCard` (`TransformingSurfaceBox`, `PanelElevated`, full `1.dp` border `Accent.copy(alpha = 0.7f)`, title `"{idx+1}. {stage.name}"`, target weight, `formatGuidedStepWindow`, and full multi-line `stage.instruction` when `isNotBlank()`).
     - If `state.recipe.stages.isNotEmpty()`: `ListSubHeader` (`"Stages (${state.currentStageIndex + 1}/${state.recipe.stages.size})"`) + `itemsIndexed(state.recipe.stages, key = { _, stage -> "stage_${stage.id}" })` rendering `GuidedStageRow` (`Done` in `StatusSuccess` + muted text for `PAST`; `Now` in `Accent` + `PanelElevated` + full `1.dp` `Accent` border for `ACTIVE`; `Foreground` / `ForegroundSecondary` + `PanelBorder` for `UPCOMING`).
   - When `state.mode == WatchBrewMode.FREE_BREW && state.splits.isNotEmpty()`: keep existing `Splits` header and rows.
   - `item(key = "bottom_spacer")`.

- [ ] **Step 4: Run `WearScreensTest` to verify it passes**

Run: `cd apps/wearos && ./gradlew :app:testDebugUnitTest --tests "com.brewlog.app.ui.WearScreensTest"`
Expected: PASS.

- [ ] **Step 5: Commit**

```bash
git add apps/wearos/app/src/main/java/com/brewlog/app/ui/ActiveBrewScreen.kt apps/wearos/app/src/test/java/com/brewlog/app/ui/WearScreensTest.kt
git commit -m "feat(wearos): show step target timestamp and below-the-fold details in Guided Recipe mode"
```

---

### Task 5: Wire `SettingsScreen` & Updated `ActiveBrewScreen` in `MainActivity`

**Files:**
- Modify: `apps/wearos/app/src/main/java/com/brewlog/app/MainActivity.kt`

**Interfaces:**
- Consumes: `HomeScreen(..., hapticsEnabled, onOpenSettings)` (Task 3), `SettingsScreen(hapticsEnabled, onToggleHaptics)` (Task 2), `ActiveBrewScreen(state, isAmbient, onPauseResume, onReset, onSplit, onFinish)` (Task 4).
- Produces: `ROUTE_SETTINGS = "settings"` destination inside `SwipeDismissableNavHost`.

- [ ] **Step 1: Update `MainActivity.kt`**

- Pass `hapticsEnabled = hapticsEnabled` and `onOpenSettings = { navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true } }` to `HomeScreen`.
- Remove `hapticsEnabled` and `onToggleHaptics` arguments from `ActiveBrewScreen`.
- Add `composable(ROUTE_SETTINGS)` rendering `SettingsScreen(hapticsEnabled = hapticsEnabled, onToggleHaptics = { enabled -> app.hapticEngine.setEnabled(enabled) })`.
- Add `private const val ROUTE_SETTINGS = "settings"` in `companion object`.

- [ ] **Step 2: Compile debug APK and run Wear OS unit tests**

Run: `cd apps/wearos && ./gradlew :app:assembleDebug :app:testDebugUnitTest`
Expected: `BUILD SUCCESSFUL` and all Wear OS unit tests passing.

- [ ] **Step 3: Commit**

```bash
git add apps/wearos/app/src/main/java/com/brewlog/app/MainActivity.kt
git commit -m "feat(wearos): wire SettingsScreen route and drop haptics props from ActiveBrewScreen"
```

---

### Task 6: Emulator Verification (`Wear_OS_XL_Round`) & Required Docs

**Files:**
- Modify: `README.md`
- Modify: `docs/ROADMAP.md`
- Create: `docs/devlogs/2026-12-19-issue-100-wearos-step-target-and-settings.md`

**Interfaces:**
- Consumes: Built APK `apps/wearos/app/build/outputs/apk/debug/app-debug.apk`.
- Produces: Visual verification evidence on `Wear_OS_XL_Round` and updated milestone docs per `AGENTS.md`.

- [ ] **Step 1: Boot `Wear_OS_XL_Round` (if not already running) and find its `emulator-...` serial**

Run: `adb devices` (and if no `Wear_OS_XL_Round` emulator is booted, launch `/Users/greglawrence/Library/Android/sdk/emulator/emulator -avd Wear_OS_XL_Round` in the background and wait for `adb -s emulator-... wait-for-device`). Always pass `-s emulator-...` on every `adb` command.

- [ ] **Step 2: Install debug APK and visually verify all states**

- Install: `adb -s emulator-... install -r apps/wearos/app/build/outputs/apk/debug/app-debug.apk`
- Launch: `adb -s emulator-... shell am start -n com.brewlog.app/.MainActivity`
- Capture and inspect screenshots (`adb -s emulator-... exec-out screencap -p > ...`):
  1. `HomeScreen` scrolled to `Settings` entry (`Haptics: On`).
  2. `SettingsScreen` toggling `Haptics` Off/On and swiping back.
  3. Guided Recipe `ActiveBrewScreen` dial running (`{weight} by {MM:SS}`, Outfit Regular clock, `Next: ...`), paused (`Resume` + `Finish` visible), and scrolled below the fold (`Reset` -> `Current Step` -> `Stages` with `Done` / `Now` / upcoming).
  4. Verify ambient mode appearance if available via emulator (`cmd`/screen dim or Robolectric verification).
- Fix any visual clipping or spacing defects found, rebuild, reinstall, and re-screenshot.

- [ ] **Step 3: Update `README.md`, `docs/ROADMAP.md`, and create devlog**

Per `AGENTS.md`:
- Update `README.md` Key Features to mention Guided Recipe step target timestamps (`{weight} by {MM:SS}`), below-the-fold step instructions/stage timeline, Outfit tabular numerals, and Watch `SettingsScreen` with persisted haptics.
- Update `docs/ROADMAP.md` with issue `#100` completed item referencing the devlog.
- Create `docs/devlogs/2026-12-19-issue-100-wearos-step-target-and-settings.md` covering summary, architecture/file changes, privacy/performance notes, and verification evidence (unit tests + `Wear_OS_XL_Round` checks).

- [ ] **Step 4: Commit docs (and any visual polish fixes)**

```bash
git add README.md docs/ROADMAP.md docs/devlogs/2026-12-19-issue-100-wearos-step-target-and-settings.md
git commit -m "docs(wearos): document issue #100 guided step target and settings"
```

---

## Self-Review

1. **Spec coverage:**
   - Typography (`BrewLogWearTheme.kt` Outfit Regular + `tnum`): Task 1.
   - `SettingsScreen` + `BrewHapticEngine` persistence: Task 2.
   - `HomeScreen` `Settings` entry: Task 3.
   - `ActiveBrewScreen` dial `{weight} by {MM:SS}`, `AmbientActiveBrewFace` parity, post-stage tail helper, `Reset` -> `Current Step` -> `Stages` below fold, `Haptics` removed: Task 4.
   - `MainActivity` `ROUTE_SETTINGS` wiring + cleanup: Task 5.
   - `Wear_OS_XL_Round` emulator verification + `AGENTS.md` docs: Task 6.
2. **Type/signature consistency:**
   - `BrewHapticEngine(performer, initialEnabled = true, onEnabledChanged = {})` matches Task 2 and `BrewLogWearApplication`.
   - `SettingsScreen(hapticsEnabled, onToggleHaptics)` matches Task 2 and Task 5.
   - `HomeScreen(..., hapticsEnabled, onOpenSettings)` matches Task 3 and Task 5.
   - `ActiveBrewScreen(state, isAmbient, onPauseResume, onReset, onSplit, onFinish)` matches Task 4 and Task 5.
3. **Review Focus coverage:** All 5 items map directly to tests in Task 4 (`10.6 oz by 02:00` on `192dp` paused + ambient, post-stage tail `02:00 -> 03:00`, blank instruction / zero-duration / null stage, prefixed `"stage_${stage.id}"` keys, `192dp` paused hiding only `Next:`).
4. **No placeholder steps:** Every step names exact files, signatures, behaviors, and verification commands.
