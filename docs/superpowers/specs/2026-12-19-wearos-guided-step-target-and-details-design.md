# Wear OS Guided Recipe Step Target & Details Design

**Issue:** [#100 — ui(wearos): show step target timestamp and step details during Guided Recipe brew](https://github.com/Chewieez/brewlog/issues/100)  
**Date:** 2026-12-19  
**Status:** Approved & Implemented (PR #101)

---

## Intent & Why

During an active Guided Recipe brew on Wear OS (`ActiveBrewScreen`), the dial counts **up** to match the web and mobile brew timers (`00:00`, `00:01`, ...). Today, the watch dial shows only the stage name, elapsed clock, target water (`-> 50g`), and `Next: <stage>`—with no indication of **when the current step ends** or **how to read the current step's instruction and upcoming stages** once the brew starts.

Brewers pouring with one hand need to glance at their wrist and immediately answer two questions:
1. **Dial (above the fold):** What water weight am I pouring to, and **by what timestamp** does the clock need to reach it?
2. **Scroll (below the fold):** What are the full instructions for this step, and where am I in the overall pour timeline?

---

## Goals, Non-Goals & Anti-Goals

### Goals
- Clearly show the current step's target timestamp alongside its target water weight on the Guided Recipe dial (`{weight} by {MM:SS}`) across both `192dp` and `227dp` round watches.
- Mirror that concise target readout in `AmbientActiveBrewFace` while keeping ambient mode high-contrast and minimal.
- Move the global `Haptics` toggle out of `ActiveBrewScreen` into a dedicated Watch `SettingsScreen` reachable from the bottom of `HomeScreen`, persisted across launches.
- Below the dial fold in Guided Recipe mode, render `Reset` first, followed by a **Current Step** detail card and a **Stages** timeline with distinct **past / active / upcoming** states.
- Align Wear OS numeral typography with the web and mobile apps by switching `TimerNumeralStyle` and typography `numeral*` styles from `JetBrainsMonoFontFamily` to `OutfitFontFamily` (Regular `400` with `fontFeatureSettings = "tnum"`).
- Replace the `->` prefix on water targets with clean phrasing (`{weight} by {MM:SS}` on Guided Recipe active and ambient dials; `30g dose • 500g water` in neutral `ForegroundSecondary` on `PreBrewScreen`, removing all `->` UI strings across Wear OS).

### Non-Goals
- Changing timer counting direction (count-up remains the source of truth across web, mobile, and watch).
- Modifying phone-watch DataLayer sync schemas, `BrewTimerEngine` tick/haptic timing, or Free Brew split behavior.
- Adding new font asset files (bundled `outfit_regular.ttf`, `outfit_medium.ttf`, `outfit_semibold.ttf`, `outfit_bold.ttf` in `res/font/` are already sufficient).

### Anti-Goals
- Never crowd `192dp` round dials so text clips into the inner bezel ring or pushes the `Pause`/`Finish` pills off-screen.
- Never drop the target timestamp when paused on `192dp` (the user still needs to see the step target when resuming).
- Never use emoji, native `<select>`, or one-sided accent borders on cards.

---

## Constraints

- **Round Viewports:** Must fit cleanly without overlap or clipping on both `192dp` (`compactViewport`, `w192dp-h192dp-round`) and `227dp` (`Wear_OS_XL_Round`, `w227dp-h227dp-round`) round screens, in running, paused (`Finish` visible), reset (`00:00`), and ambient states.
- **Wear Material 3 Ergonomics:** Below-the-fold items live inside `TransformingLazyColumn` using `TransformingSurfaceBox` / `SurfaceTransformation` / `transformedHeight` and rotary scroll compatibility.
- **Typography:** Zero `JetBrains Mono` on numbers; use `OutfitFontFamily` with `fontFeatureSettings = "tnum"` and `FontWeight.Normal` (`400`) on numerals to match web (`TimerView.tsx`) and mobile (`TimerHero.tsx`, `ActiveStageCard.tsx`).
- **Emulator Target:** Visual and runtime verification targets the `Wear_OS_XL_Round` AVD explicitly (`adb -s emulator-...`).

---

## Approaches Considered

### Approach 1 (Selected): UI-Derived Step Target & Timeline Helpers + Theme Numeral Update
- Derive the step target end timestamp and stage timeline state (`PAST`, `ACTIVE`, `UPCOMING`) via pure helper functions in `ActiveBrewScreen.kt` from existing `BrewTimerUiState` fields (`currentStage`, `currentStageIndex`, `elapsedSeconds`, `recipe`).
- Update `BrewLogWearTheme.kt` (`TimerNumeralStyle` and `numeral*` typography) to use `OutfitFontFamily` + `tnum` with `FontWeight.Normal`.
- **Trade-offs:** Leaves `BrewTimerUiState` and `BrewTimerEngine` untouched (zero churn to DataLayer sync or engine test fixtures) while keeping all derivation logic directly unit-testable alongside `computeDialSweepAngles` in `WearScreensTest`.

### Approach 2 (Rejected): Extend `BrewTimerUiState` in `BrewTimerEngine`
- Add `currentStageTargetSecond` and `stageTimelineItems` directly to `BrewTimerUiState` inside `BrewTimerEngine.publishStateLocked`.
- **Trade-offs:** Duplicates derived state already available on `BrewTimerUiState` and forces updates across every `BrewTimerUiState(...)` construction in `BrewTimerEngineTest` and `WearScreensTest` with no functional gain.

---

## Detailed Design

### 1. Theme Typography (`BrewLogWearTheme.kt`)
- Update `BrewLogWearColors.TimerNumeralStyle` to:
  - `fontFamily = OutfitFontFamily`
  - `fontFeatureSettings = "tnum"`
  - `fontWeight = FontWeight.Normal` (Regular `400`, matching the clean display numerals on web and mobile; callers may override `fontWeight` where Medium/SemiBold emphasis is explicitly desired, such as weight targets)
- Update `BrewLogWearTypography` (`numeralExtraLarge` through `numeralExtraSmall`) from `JetBrainsMonoFontFamily` to `OutfitFontFamily` with `fontFeatureSettings = "tnum"` so all Wear OS screens (`HomeScreen`, `PreBrewScreen`, `ActiveBrewScreen`, `BrewCompleteScreen`) stay consistent.

### 2. Target Timestamp Calculation (`ActiveBrewScreen.kt`)
Add a pure internal helper `resolveGuidedStepTargetSecond(stage: WatchStage?, recipe: WatchRecipe, elapsedSeconds: Int, nextStage: WatchStage? = null): Int?`:
- When `stage != null` and `stage.durationSeconds > 0`:
  - `stageEnd = stage.startSecond + stage.durationSeconds`
  - If `elapsedSeconds >= stageEnd`: return `nextStage.startSecond` when `nextStage != null && nextStage.startSecond > stageEnd` (inter-stage gap), or `recipe.totalTimeSeconds` when `nextStage == null && recipe.totalTimeSeconds > stageEnd` (final-stage tail, such as `preset-aeropress-inverted` ending stage 4 at `02:10` with `totalTimeSeconds = 150`).
  - Otherwise return `stageEnd`.
- When `stage == null` or `stage.durationSeconds <= 0`:
  - Return `nextStage?.startSecond?.takeIf { it > 0 } ?: recipe.totalTimeSeconds.takeIf { it > 0 }`.

### 3. Dial Hero (`ActiveBrewScreen.kt` — `active_dial_hero`)
In `WatchBrewMode.RECIPE`:
- **Stage header:** Keep 1-line with ellipsis (`"${state.currentStageIndex + 1}/$totalStages • $stageName"`, `11.sp` / `38.dp` horizontal inset on `compactViewport`, `12.sp` / `28.dp` on `227dp`+, `maxLines = 1`), preserving clearance inside the inner total-progress arc on `192dp`.
- **Count-up clock:** `formatTimerClock(displaySeconds)` in `TimerNumeralStyle` (`Outfit` Regular `400`, `tnum`), `30.sp` inside an unclipped `24.dp` slot (`wrapContentHeight(unbounded = true)`) on `compactViewport` (`<210dp`) and `40.sp` on `227dp`+.
- **Target readout row (replaces `-> {weight}`):**
  - Render `{weight} by {MM:SS}` when `resolveGuidedStepTargetSecond(...)` returns a non-null timestamp, or `{weight}` alone if no target timestamp exists.
  - Format with an `AnnotatedString` (`buildTargetReadoutAnnotatedString`) where `{weight}` and `{MM:SS}` use `valueColor = BrewLogWearColors.ForegroundSecondary` (`FontWeight.SemiBold`) and `" by "` uses `separatorColor = BrewLogWearColors.Accent` (`FontWeight.Normal`), keeping tabular numerals (`tnum`).
  - Font size: `12.5.sp` on `192dp`, `15.sp` on `227dp`+, `maxLines = 1`, `TextOverflow.Ellipsis` (fits worst-case imperial widths such as `10.6 oz by 01:15` inside the `151dp` inner total-progress arc diameter on `192dp`).
- **Secondary line (`Next:` / instruction):**
  - Always reserved and displayed when non-blank (`12.dp` on `192dp`, `13.dp` on `227dp`+), including when paused on `192dp`, so there is no blank band or vertical button shift between running and paused states.
  - Shows `state.nextStage?.let { "Next: ${it.name}" } ?: state.currentStage?.instruction ?: ""`.
- **Free Brew mode:** Unchanged behavior (renders split count/interval), styled with `TimerNumeralStyle` (`Outfit` + `tnum`).

### 4. Ambient Mode (`AmbientActiveBrewFace`)
- In `WatchBrewMode.RECIPE`:
  - Stage name (`ForegroundSecondary`, `12.sp`, `maxLines = 1`).
  - Count-up clock (`42.sp`, `TimerNumeralStyle` with `Outfit` Regular `400` + `tnum`, `Foreground`).
  - Target readout: `{weight} by {MM:SS}` (`13.sp` on `<210dp` / `14.sp` default, `valueColor = ForegroundSecondary` (`8.33:1` on `#000000`) for weight & timestamp, `separatorColor = AmbientAccent` (`#B87042`, `5.43:1` on `#000000`) for `" by "`).

### 5. Below the Fold in `ActiveBrewScreen.kt`
Render below-the-fold items inside `TransformingLazyColumn` in this order (with `Haptics` removed from `ActiveBrewScreen`):
1. **`action_reset` (`Reset` button)** — first item below the dial in both Guided Recipe and Free Brew modes, preserving one-flick reset access and muscle memory across modes.
2. **Guided Recipe mode (`WatchBrewMode.RECIPE`):**
   - **`Current Step` subheader + detail card** (shown when `state.currentStage != null`):
     - `ListSubHeader` with `"Current Step"` (`Accent`, `12.sp`, `SemiBold`).
     - `TransformingSurfaceBox` (`PanelElevated`, full `1.dp` border in `Accent.copy(alpha = 0.7f)`—full border, never one-sided):
       - Header row: `"{index + 1}. {stage.name}"` (`Foreground`, `SemiBold`, `13.sp`, wraps up to 2 lines) + target water weight (`Accent`, `SemiBold`, `tnum`, `13.sp`).
       - Timing row: `"{MM:SS} - {MM:SS} ({duration}s)"` using `stage.startSecond` and `stageEnd = stage.startSecond + stage.durationSeconds` (`ForegroundSecondary`, `tnum`, `11.5.sp`). When `targetSecond > stageEnd`, append `" · Next at {MM:SS}"` for inter-stage gaps or `" · Finish by {MM:SS}"` during a post-final-stage tail.
       - Instruction body (when `stage.instruction.isNotBlank()`): full `stage.instruction` (`ForegroundSecondary`, `12.sp`, multi-line, no truncation).
   - **`Stages` subheader + stage timeline items** (shown when `state.recipe.stages.isNotEmpty()`):
     - `ListSubHeader` with `"Stages (${state.currentStageIndex + 1}/${state.recipe.stages.size})"`.
     - `itemsIndexed(state.recipe.stages, key = { _, stage -> "stage_${stage.id}" })`:
       - Derive `StageTimelineStatus` (my call, matching mobile `StageTimeline.tsx` so `Stages` never disagrees with `Current Step` during a post-stage tail):
         - `PAST`: `state.isFinished || index < state.currentStageIndex`
         - `ACTIVE`: `!state.isFinished && index == state.currentStageIndex`
         - `UPCOMING`: `index > state.currentStageIndex`
       - Visual differentiation (text + status label + container/border, never color alone):
         - **PAST:** `Panel` container, `PanelBorder`, `ForegroundSecondary` text (`7.22:1` on `Panel`), status badge `"Done"` (`StatusSuccess`), start-to-end window `00:00 - 00:45`.
         - **ACTIVE:** `PanelElevated` container, `Accent` `1.dp` full border, stage title in `Accent` (`SemiBold`), status badge `"Now"` (`Accent`), window + duration, water weight in `Accent`.
         - **UPCOMING:** `Panel` container, `PanelBorder`, stage title in `Foreground`, secondary window + water weight in `ForegroundSecondary`.
3. **Free Brew mode (`WatchBrewMode.FREE_BREW`):**
   - `Splits` subheader + split rows below `action_reset` when `state.splits.isNotEmpty()`.
4. **`bottom_spacer`** at the end of the column.

### 6. Watch Settings Screen & Haptics Migration (`HomeScreen.kt`, `SettingsScreen.kt`, `MainActivity.kt`, `BrewHapticEngine.kt`, `BrewLogWearApplication.kt`)
- **Remove `Haptics` from `ActiveBrewScreen`:** Drop `hapticsEnabled` and `onToggleHaptics` parameters from `ActiveBrewScreen` and its callers (`MainActivity.kt`, `WearScreensTest.kt`).
- **`HomeScreen.kt`:** Add an `onOpenSettings: () -> Unit` callback and a `"Settings"` button (`TransformingSurfaceBox` at the bottom of `TransformingLazyColumn`, below `Presets`, with a leading `ic_settings_gear` icon and clean `"Settings"` label without a `Haptics` subtitle).
- **`SettingsScreen.kt` (new):** Wear Material 3 `ScreenScaffold` + `TransformingLazyColumn` with `"Settings"` `ListSubHeader` and the `"Haptics"` `SwitchButton` (`On` / `Off` secondary label, matching the existing toggle styling). Back navigation uses `SwipeDismissableNavHost`'s built-in swipe-to-dismiss (`ROUTE_SETTINGS = "settings"` in `MainActivity.kt`).
- **Persistence (`BrewHapticEngine.kt` / `BrewLogWearApplication.kt`):** Accept optional initial state and `onChanged: (Boolean) -> Unit` callback (or `SharedPreferences` backed in `BrewLogWearApplication` using `"brewlog_wear_prefs"` / `"haptics_enabled"`, defaulting to `true`) so existing `BrewHapticEngineTest` unit tests remain clean and toggle state persists across watch app restarts.

### 7. Verification & Testing Plan
- **Unit / Compose Robolectric tests (`WearScreensTest.kt`, `BrewHapticEngineTest.kt`):**
  - Update existing `-> 300g` assertions to `300g by 02:00` (for `customRecipe` stage 2 `45s + 75s = 120s`), and update `ActiveBrewScreen` callers after removing `hapticsEnabled`/`onToggleHaptics`.
  - Remove the `"Haptics"` assertion from the `ActiveBrewScreen` Free Brew test and add tests for `HomeScreen`'s `Settings` entry and `SettingsScreen`'s `Haptics` toggle.
  - Add/expand tests across both `w192dp-h192dp-round` and `w227dp-h227dp-round`:
    - Verify dial shows `{weight} by {MM:SS}` in running, paused (with `Finish` still visible and `{weight} by {MM:SS}` still displayed on `192dp`), and ambient states.
    - Verify `resolveGuidedStepTargetSecond` handles standard stages and post-final-stage tail (`elapsedSeconds >= stageEnd` while `< totalTimeSeconds`).
    - Verify scrolling below the dial in Guided Recipe mode displays `Reset`, `"Current Step"` (with active stage's full `instruction`), and `"Stages"` with distinct `Done` / `Now` / upcoming stage rows.
- **Emulator verification (`Wear_OS_XL_Round`):**
  - Boot `Wear_OS_XL_Round` via `/Users/greglawrence/Library/Android/sdk/emulator/emulator -avd Wear_OS_XL_Round`, target `adb -s emulator-...` explicitly, install the debug APK, verify `HomeScreen` -> `SettingsScreen` (`Haptics` toggle) and Guided Recipe `ActiveBrewScreen` (dial, scrolled `Reset` -> `Current Step` -> `Stages`, and ambient state) visually.

---

## Left to the Builder
- Exact vertical padding/spacing micro-adjustments (dp/sp) if `WearScreensTest` or `Wear_OS_XL_Round` screenshots reveal any tightness on `192dp` paused state or rotary scroll ergonomics.
- Any composable extraction (`GuidedCurrentStepCard`, `GuidedStageRow`) to keep `ActiveBrewScreen.kt` clean and readable.
